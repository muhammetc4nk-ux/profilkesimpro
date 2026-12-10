"""Incremental account chat backups and authorized missing-message recovery."""
import contextlib
import logging
import threading
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

ZONE = ZoneInfo('Europe/Istanbul')
COLUMNS = ('id,author,recipient,room,body,created,reply_to,url,retracted_at,'
           'attachment_kind,attachment_name,attachment_mime,attachment_data,attachment_size')
SCHEMA = (
    '''CREATE TABLE IF NOT EXISTS chat_backup_messages (
       id TEXT PRIMARY KEY, author TEXT NOT NULL REFERENCES chat_profiles(id) ON DELETE CASCADE,
       recipient TEXT REFERENCES chat_profiles(id) ON DELETE CASCADE,
       room TEXT NOT NULL, body TEXT NOT NULL, created BIGINT NOT NULL, reply_to TEXT,
       url TEXT, retracted_at BIGINT, attachment_kind TEXT, attachment_name TEXT,
       attachment_mime TEXT, attachment_data BYTEA, attachment_size INTEGER)''',
    '''CREATE INDEX IF NOT EXISTS chat_backup_author ON chat_backup_messages(author,created)''',
    '''CREATE INDEX IF NOT EXISTS chat_backup_recipient ON chat_backup_messages(recipient,created)''',
    '''CREATE TABLE IF NOT EXISTS chat_backup_daily (
       day TEXT PRIMARY KEY, completed BIGINT NOT NULL)''',
    '''CREATE TABLE IF NOT EXISTS chat_backup_manual (
       profile TEXT PRIMARY KEY REFERENCES chat_profiles(id) ON DELETE CASCADE, completed BIGINT NOT NULL)''',
)

VISIBLE = '''(EXISTS (SELECT 1 FROM chat_group_members gm WHERE gm.room=m.room AND gm.profile=?)
              OR ((m.author=? OR m.recipient=?) AND
              (m.author=m.recipient OR EXISTS (
               SELECT 1 FROM chat_friends f WHERE f.accepted=1 AND
                ((f.first_id=m.author AND f.second_id=m.recipient) OR
                 (f.second_id=m.author AND f.first_id=m.recipient))))))
              AND NOT EXISTS (SELECT 1 FROM chat_history_clears cleared WHERE
                               cleared.room=m.room AND cleared.viewer=? AND m.created<=cleared.cleared)'''

def copy_missing(db, member=None):
    # Message bodies are immutable. Retractions and attachment removals scrub the mirror in the same transaction.
    scope = ' AND ' + VISIBLE if member else ''
    params = (member, member, member, member) if member else ()
    db.execute(f'''INSERT INTO chat_backup_messages ({COLUMNS})
                   SELECT m.id,m.author,m.recipient,m.room,m.body,m.created,r.original,l.url,t.retracted_at,
                          a.kind,a.name,a.mime,a.data,a.size
                   FROM chat_messages m
                   LEFT JOIN chat_replies r ON r.message=m.id
                   LEFT JOIN chat_links l ON l.message=m.id
                   LEFT JOIN chat_retractions t ON t.message=m.id
                   LEFT JOIN chat_attachments a ON a.message=m.id
                   WHERE NOT EXISTS (SELECT 1 FROM chat_backup_messages b WHERE b.id=m.id){scope}
                   ON CONFLICT(id) DO NOTHING''', params)


def status(db, member):
    daily = db.execute('SELECT MAX(completed) AS value FROM chat_backup_daily').fetchone()['value']
    manual = db.execute('SELECT completed FROM chat_backup_manual WHERE profile=?', (member,)).fetchone()
    count = db.execute(f'SELECT COUNT(*) AS value FROM chat_backup_messages m WHERE {VISIBLE}',
                       (member, member, member, member)).fetchone()['value']
    return {'daily': daily, 'manual': manual['completed'] if manual else None, 'count': count}


def manual(db, member):
    copy_missing(db, member)
    db.execute('''INSERT INTO chat_backup_manual(profile,completed) VALUES(?,?)
                  ON CONFLICT(profile) DO UPDATE SET completed=excluded.completed''',
               (member, int(datetime.now(ZONE).timestamp())))
    return status(db, member)


def daily(app, now=None):
    now = now or datetime.now(ZONE)
    if now.hour < 3:
        return
    today = now.date().isoformat()
    with app.db() as db:
        if db.execute('SELECT 1 FROM chat_backup_daily WHERE day=?', (today,)).fetchone():
            return
    with app.db(serialize=True) as db:
        if db.execute('SELECT 1 FROM chat_backup_daily WHERE day=?', (today,)).fetchone():
            return
        copy_missing(db)
        db.execute('INSERT INTO chat_backup_daily(day,completed) VALUES(?,?)',
                   (today, int(now.timestamp())))


def ready(app):
    now = datetime.now(ZONE)
    day = now.date() - timedelta(days=int(now.hour < 3))
    with app.db() as db:
        return bool(db.execute('SELECT 1 FROM chat_backup_daily WHERE day=?', (day.isoformat(),)).fetchone())


def clear_attachment(db, message_id):
    db.execute('''UPDATE chat_backup_messages SET attachment_kind=NULL,attachment_name=NULL,
                  attachment_mime=NULL,attachment_data=NULL,attachment_size=NULL WHERE id=?''', (message_id,))


def retract(db, message_id, moment):
    clear_attachment(db, message_id)
    db.execute("UPDATE chat_backup_messages SET body='',url=NULL,reply_to=NULL,retracted_at=? WHERE id=?",
               (moment, message_id))


def restore(db, member):
    # Restore only missing rows. Existing messages and newer changes take precedence.
    rows = db.execute(f'''INSERT INTO chat_messages(id,author,recipient,room,body,created)
                          SELECT m.id,m.author,m.recipient,m.room,m.body,m.created FROM chat_backup_messages m
                          WHERE {VISIBLE} AND NOT EXISTS (SELECT 1 FROM chat_messages x WHERE x.id=m.id)
                          ON CONFLICT(id) DO NOTHING RETURNING id''', (member, member, member, member)).fetchall()
    for item in rows:
        message_id = item['id']
        db.execute('''INSERT INTO chat_retractions(message,retracted_at)
                       SELECT id,retracted_at FROM chat_backup_messages WHERE id=? AND retracted_at IS NOT NULL
                       ON CONFLICT(message) DO NOTHING''', (message_id,))
        db.execute('''INSERT INTO chat_links(message,url)
                      SELECT id,url FROM chat_backup_messages WHERE id=? AND url IS NOT NULL AND retracted_at IS NULL
                      ON CONFLICT(message) DO NOTHING''', (message_id,))
        db.execute('''INSERT INTO chat_attachments(message,author,kind,name,mime,data,size)
                      SELECT id,author,attachment_kind,attachment_name,attachment_mime,attachment_data,attachment_size
                      FROM chat_backup_messages WHERE id=? AND attachment_data IS NOT NULL AND retracted_at IS NULL
                      ON CONFLICT(message) DO NOTHING''', (message_id,))
        db.execute('''INSERT INTO chat_replies(message,original)
                      SELECT b.id,b.reply_to FROM chat_backup_messages b JOIN chat_messages m ON m.id=b.reply_to
                      WHERE b.id=? AND b.retracted_at IS NULL AND b.room=m.room
                      ON CONFLICT(message) DO NOTHING''', (message_id,))
    return len(rows)


@contextlib.contextmanager
def scheduled(app):
    stopped = threading.Event()

    def worker():
        while not stopped.is_set():
            try:
                daily(app)
            except Exception:
                logging.getLogger(__name__).warning('Günlük sohbet yedeği tamamlanamadı.')
            stopped.wait(15 * 60)

    thread = threading.Thread(target=worker, name='chat-backup', daemon=True)
    thread.start()
    try:
        yield
    finally:
        stopped.set()
        thread.join(timeout=2)
