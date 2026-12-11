'use strict';

const MeasureTools = (() => {
 const svgNS = 'http://www.w3.org/2000/svg';
 const stageWidth = 960;
 const stageHeight = 640;
 const palette = [
  ['Albert Antrasit', '#3d4348'], ['GTI Antrasit', '#50555b'],
  ['GTI Natural Bronz', '#8f775e'], ['Naturel Alüminyum', '#b6babd'],
  ['Bronz', '#8a694f'], ['RAL 7016 Antrasit Gri', '#383e42'],
  ['RAL 9005 Siyah', '#141416'], ['RAL 9016 Beyaz', '#f1f0ea'],
  ['RAL 8017 Kahverengi', '#49352f'], ['RAL 7035 Açık Gri', '#c8cbc7']
 ];
 const templates = {
  door: ['Tek kanat kapı', 'M14 88V12H86V88 M14 12L86 50 14 88 M76 47V56'],
  doubleDoor: ['Çift kanat kapı', 'M14 88V12H86V88 M50 12V88 M14 12L50 50 14 88 M86 12L50 50 86 88 M44 47V56 M56 47V56'],
  slider: ['İki kanat sürme', 'M11 13H55V87H11Z M45 13H89V87H45Z M23 50H75 M32 43L23 50 32 57 M66 43L75 50 66 57'],
  threeTrack: ['Üç kanat sürme', 'M10 13H40V87H10Z M35 13H65V87H35Z M60 13H90V87H60Z M68 50H26L34 43 M26 50L34 57'],
  fixedWindow: ['Sabit pencere', 'M12 12H88V88H12Z M22 77L77 22 M38 77L77 38'],
  sashWindow: ['Çift açılım pencere', 'M12 12H88V88H12Z M12 88L88 50 12 12 M12 88L50 12 88 88'],
  folding: ['Katlanır cam balkon', 'M9 12H91V88H9Z M30 12V88 M50 12V88 M70 12V88 M9 50L30 30 50 50 70 30 91 50'],
  guillotine: ['Giyotin cam', 'M12 12H88V88H12Z M12 38H88 M12 63H88 M50 70V25 M43 32L50 25 57 32'],
  pleatedScreen: ['Plise sineklik', 'M11 12H89V88H11Z M18 13L25 87 32 13 39 87 46 13 53 87 60 13 67 87 74 13 81 87'],
  railing: ['Cam korkuluk', 'M12 30H88 M18 30V82 M50 30V82 M82 30V82 M11 82H89 M26 66L43 48 M57 66L74 48'],
  skylight: ['Cam tavan', 'M8 82L24 19H92L76 82Z M31 82L47 19 M54 82L70 19 M16 50H84'],
  vent: ['Menfez', 'M10 24H90V76H10Z M18 35H82 M18 45H82 M18 55H82 M18 65H82']
 };
 const modes = [
  ['select', 'Seç / taşı'], ['line', 'Çizgi'], ['rect', 'Dikdörtgen'],
  ['ellipse', 'Elips'], ['polygon', 'Çokgen'], ['pen', 'Serbest çizim'],
  ['dimension', 'Ölçülendir'], ['text', 'Yazı'], ['pan', 'Gezin']
 ];
 const hint = {
  select: 'Çizimi seçerek taşıyabilir veya aşağıdan değerlerini düzenleyebilirsin.',
  line: 'İki uç seç veya bir uçtan diğerine sürükle.',
  rect: 'Karşılıklı iki köşe seç veya sürükle.',
  ellipse: 'Alanı belirlemek için karşılıklı iki köşe seç veya sürükle.',
  polygon: 'Köşelere sırayla dokun. Bitir veya Şekli kapat düğmesini kullan.',
  pen: 'Parmağınla veya fareyle çiz.',
  dimension: 'Ölçü çizgisinin iki ucunu seç ve değerini mm olarak gir.',
  text: 'Yazıyı yerleştirmek istediğin noktayı seç.',
  pan: 'Yakınlaştırdığın çizimde kaydırarak gezin.'
 };
 const format = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 2 });
 const infoFields = [
  ['title', 'İş / ölçü adı', 'input'],
  ['width', 'Toplam en (mm)', 'input'], ['height', 'Toplam boy (mm)', 'input'],
  ['marble', 'Mermer bozukluğu / terazisizlik', 'textarea'],
  ['ceiling', 'Tavan terazisizliği', 'textarea'], ['notes', 'Saha notları', 'textarea'],
  ['vent', 'Menfez', 'select'], ['flue', 'Kombi bacası', 'select']
 ];
 const defaultColor = { name: palette[0][0], hex: palette[0][1] };
 const blank = () => ({ shapes: [], info: {}, color: { ...defaultColor } });
 const fontSize = shape => Math.max(8, Math.min(96, Number(shape.fontSize) || (shape.type === 'dimension' ? 15 : 17)));
 const anchors = [['Sol', 'start'], ['Orta', 'middle'], ['Sağ', 'end']];
 const textAnchor = shape => anchors.some(([, value]) => value === shape.anchor)
  ? shape.anchor : shape.type === 'dimension' ? 'middle' : 'start';
 const isColor = value => typeof value === 'string' && /^#[0-9a-f]{6}$/i.test(value);

 function html(parent, tag, text, className) {
  const node = document.createElement(tag);
  if (text) node.textContent = text;
  if (className) node.className = className;
  parent.append(node);
  return node;
 }

 function svg(parent, tag, attributes, text) {
  const node = document.createElementNS(svgNS, tag);
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  if (text) node.textContent = text;
  parent.append(node);
  return node;
 }

 function button(parent, text, action) {
  const node = html(parent, 'button', text);
  node.type = 'button';
  node.addEventListener('click', action);
  return node;
 }

 function field(parent, label, type) {
  return html(html(parent, 'label', label), type);
 }

 function option(parent, label, value) {
  const node = html(parent, 'option', label);
  node.value = value;
  return node;
 }

 function millimetres(value) {
  const normalized = value.trim().replace(',', '.');
  if (!/^\d+(?:\.\d{1,2})?$/.test(normalized)) return null;
  const size = Number(normalized);
  return size > 0 && size <= 999999 ? size : null;
 }

 function prepareStage(root) {
  const defs = svg(root, 'defs', {});
  const pattern = svg(defs, 'pattern', { id: 'measureGrid', width: 20, height: 20, patternUnits: 'userSpaceOnUse' });
  svg(pattern, 'path', { d: 'M 20 0 H 0 V 20', fill: 'none', stroke: '#e0e7ec', 'stroke-width': 1 });
  svg(root, 'rect', { width: stageWidth, height: stageHeight, fill: '#fafcfd' });
  return svg(root, 'rect', { width: stageWidth, height: stageHeight, fill: 'url(#measureGrid)' });
 }

 function drawShape(layer, shape, selected = false) {
  const [start, end = start] = shape.points;
  const ink = selected ? '#007a97' : shape.color;
  const group = svg(layer, 'g', {});
  const style = { stroke: ink, 'stroke-width': selected ? 3 : 2.5, 'stroke-linecap': 'round', 'stroke-linejoin': 'round', fill: 'none' };
  const line = (a, b, attrs = style) => svg(group, 'line', { ...attrs, x1: a.x, y1: a.y, x2: b.x, y2: b.y });
  switch (shape.type) {
   case 'line':
    line(start, end);
    break;
   case 'template': {
    const template = Object.hasOwn(templates, shape.template) ? templates[shape.template] : null;
    if (!template) break;
    const x = Math.min(start.x, end.x), y = Math.min(start.y, end.y);
    const width = Math.abs(end.x - start.x), height = Math.abs(end.y - start.y);
    if (!width || !height) break;
    const symbol = svg(group, 'svg', {x,y,width,height,viewBox:'0 0 100 100',preserveAspectRatio:'none'});
    svg(symbol, 'rect', {x:2,y:2,width:96,height:96,fill:'transparent'});
    svg(symbol, 'rect', {...style,x:3,y:3,width:94,height:94,'vector-effect':'non-scaling-stroke'});
    svg(symbol, 'path', {...style,d:template[1],'vector-effect':'non-scaling-stroke'});
    break;
   }
   case 'rect':
    svg(group, 'rect', { ...style, x: Math.min(start.x, end.x), y: Math.min(start.y, end.y), width: Math.abs(end.x - start.x), height: Math.abs(end.y - start.y) });
    break;
   case 'ellipse':
    svg(group, 'ellipse', { ...style, cx: (start.x + end.x) / 2, cy: (start.y + end.y) / 2, rx: Math.abs(end.x - start.x) / 2, ry: Math.abs(end.y - start.y) / 2 });
    break;
   case 'polygon':
   case 'pen':
    svg(group, shape.closed ? 'polygon' : 'polyline', { ...style, points: shape.points.map(point => `${point.x},${point.y}`).join(' ') });
    break;
   case 'text':
   svg(group, 'text', { x: start.x, y: start.y, fill: ink, 'font-size': fontSize(shape), 'text-anchor': textAnchor(shape), 'font-weight': 600 }, shape.label || 'Yazı');
    break;
   case 'dimension': {
    const distance = Math.hypot(end.x - start.x, end.y - start.y);
    if (distance < 1) break;
    const ux = (end.x - start.x) / distance, uy = (end.y - start.y) / distance;
    const extension = Number.isFinite(shape.offset) ? shape.offset : 22;
    const offset = { x: -uy * extension, y: ux * extension };
    const a = { x: start.x + offset.x, y: start.y + offset.y };
    const b = { x: end.x + offset.x, y: end.y + offset.y };
    line(start, a); line(end, b); line(a, b);
    for (const [point, direction] of [[a, 1], [b, -1]]) {
     const wing = { x: point.x + direction * ux * 8, y: point.y + direction * uy * 8 };
     line(point, { x: wing.x - uy * 4, y: wing.y + ux * 4 });
     line(point, { x: wing.x + uy * 4, y: wing.y - ux * 4 });
    }
    const label = shape.label ? format.format(Number(shape.label)) + ' mm' : '… mm';
    const anchor = textAnchor(shape);
    const weight = anchor === 'start' ? 0 : anchor === 'end' ? 1 : .5;
    svg(group, 'text', { x: a.x + (b.x - a.x) * weight, y: a.y + (b.y - a.y) * weight - 7, fill: ink, 'font-size': fontSize(shape), 'font-weight': 700, 'text-anchor': anchor, stroke: '#fafcfd', 'stroke-width': 4, 'paint-order': 'stroke' }, label);
    break;
   }
  }
  return group;
 }

 function mount(host) {
  host.classList.add('measure-tool');
  const draftScope = document.querySelector('main')?.dataset.measureDraftScope || 'device';
  const storageKey = 'profilx-measure-draft-v1:' + draftScope;
  let data = blank();
  let loadFailed = false;
  try {
   const saved = JSON.parse(localStorage.getItem(storageKey) || 'null');
   if (saved && Array.isArray(saved.shapes) && saved.info && isColor(saved.color?.hex)) data = saved;
  } catch { loadFailed = true; }
  let mode = 'line', selected = -1, path = [], preview = null, gesture = null, zoom = 1;
  const undoStack = [], redoStack = [];

  const info = html(host, 'section', null, 'measure-card');
  html(info, 'h4', 'Ölçü bilgileri');
  const basic = html(info, 'div', null, 'measure-fields');
  let details;
  const controls = {};
  for (const [key, label, type] of infoFields) {
   if (key === 'marble') {
    details = html(info, 'details');
    html(details, 'summary', 'Saha notları ve tesisat');
    details = html(details, 'div', null, 'measure-fields');
   }
   const control = field(key === 'notes' ? basic : details || basic, label, type);
   controls[key] = control;
   if (type === 'select') {
    option(control, 'Belirtilmedi', '');
    option(control, 'Var', 'Var');
    option(control, 'Yok', 'Yok');
   } else if (type === 'textarea') {
    control.rows = 2;
    control.maxLength = 2000;
   } else if (key !== 'title') {
    control.inputMode = 'decimal';
    control.maxLength = 10;
   } else {
    control.maxLength = 120;
   }
   control.value = data.info[key] || '';
   control.addEventListener('input', () => {
    data.info[key] = control.value;
    save();
   });
   if (key === 'width' || key === 'height') control.addEventListener('blur', () => {
    if (control.value.trim() && millimetres(control.value) === null) {
     control.setAttribute('aria-invalid', 'true');
     status.textContent = label + ' için geçerli bir değer gir.';
    } else {
     control.removeAttribute('aria-invalid');
    }
   });
  }
  if (['marble', 'ceiling', 'notes', 'vent', 'flue'].some(key => data.info[key])) details.parentElement.open = true;

  const colors = html(host, 'details', null, 'measure-card measure-colors');
  const colorSummary = html(colors, 'summary');
  const swatches = html(colors, 'div', null, 'measure-swatches');
  const swatchButtons = palette.map(([name, hex]) => {
   const choice = button(swatches, name, () => chooseColor({ name, hex }));
   const sample = html(choice, 'span', null, 'measure-sample');
   sample.style.backgroundColor = hex;
   sample.setAttribute('aria-hidden', 'true');
   return choice;
  });
  const custom = field(colors, 'Özel renk', 'input');
  custom.type = 'color';
  custom.addEventListener('input', () => chooseColor({ name: custom.value.toUpperCase(), hex: custom.value }));
  html(colors, 'small', 'Renk örnekleri ekran önizlemesidir.').className = 'measure-hint';

  const editor = html(host, 'section', null, 'measure-card measure-editor');
  html(editor, 'h4', 'Çizim');
  const toolbar = html(editor, 'div', null, 'measure-toolbar');
  toolbar.setAttribute('role', 'group');
  toolbar.setAttribute('aria-label', 'Çizim araçları');
  const toolButtons = modes.map(([id, title]) => button(toolbar, title, () => setMode(id)));
  const templatesBar = html(editor, 'div', null, 'measure-toolbar');
  const templateChoice = field(templatesBar, 'Hazır çizim', 'select');
  for (const [value, [title]] of Object.entries(templates)) option(templateChoice, title, value);
  const templateMode = button(templatesBar, 'Görsel ekle', () => setMode('template'));
  const commands = html(editor, 'div', null, 'measure-toolbar');
  const fullscreen = button(commands, 'Tam ekran', () => {
   if (dialog.open) dialog.close();
   else {
    placeholder.replaceWith(dialog);
    dialog.append(editor);
    dialog.showModal();
    fullscreen.textContent = 'Tam ekrandan çık';
   }
  });
  const placeholder = document.createComment('Çizim düzenleyicisinin konumu');
  editor.before(placeholder);
  const dialog = document.createElement('dialog');
  dialog.className = 'measure-tool measure-fullscreen';
  dialog.setAttribute('aria-label', 'Ölçü çizimi');
  dialog.addEventListener('close', () => {
   dialog.replaceWith(placeholder, editor);
   fullscreen.textContent = 'Tam ekran';
   fullscreen.focus();
  });
  const snap = button(commands, 'Izgaraya yapış', () => {
   snap.setAttribute('aria-pressed', String(snap.getAttribute('aria-pressed') !== 'true'));
  });
  snap.setAttribute('aria-pressed', 'false');
  const back = button(commands, 'Geri al', () => history(undoStack, redoStack));
  const forward = button(commands, 'Yinele', () => history(redoStack, undoStack));
  const remove = button(commands, 'Seçileni sil', deleteSelected);
  const finish = button(commands, 'Çizgiyi bitir', () => finishPath(false));
  const close = button(commands, 'Şekli kapat', () => finishPath(true));
  const cancel = button(commands, 'İptal', resetGesture);
  const grid = button(commands, 'Izgara', () => {
   const on = grid.getAttribute('aria-pressed') === 'true';
   grid.setAttribute('aria-pressed', String(!on));
   gridLayer.setAttribute('visibility', on ? 'hidden' : 'visible');
  });
  grid.setAttribute('aria-pressed', 'true');
  button(commands, '−', () => setZoom(zoom - .25)).setAttribute('aria-label', 'Çizimi uzaklaştır');
  const scale = button(commands, '100%', () => setZoom(1));
  scale.setAttribute('aria-label', 'Yakınlaştırmayı sıfırla');
  button(commands, '+', () => setZoom(zoom + .25)).setAttribute('aria-label', 'Çizimi yakınlaştır');
  const instruction = html(editor, 'p', null, 'measure-hint');
  const viewport = html(editor, 'div', null, 'measure-viewport');
  const drawing = svg(viewport, 'svg', { viewBox: `0 0 ${stageWidth} ${stageHeight}`, role: 'img', 'aria-label': 'Ölçü çizimi' });
  const gridLayer = prepareStage(drawing);
  const shapesLayer = svg(drawing, 'g', {});
  const previewLayer = svg(drawing, 'g', { 'pointer-events': 'none', opacity: .62 });

  const inspector = html(editor, 'form', null, 'measure-inspector');
  const figures = field(inspector, 'Çizimdeki öğe', 'select');
  figures.addEventListener('change', () => {
   selected = figures.value === '' ? -1 : Number(figures.value);
   setMode('select');
  });
  const labelField = field(inspector, 'Değer', 'input');
  labelField.maxLength = 120;
  const size = field(inspector, 'Yazı boyutu', 'input');
  size.type = 'number';
  size.min = 8;
  size.max = 96;
  const anchor = field(inspector, 'Yazı hizası', 'select');
  anchors.forEach(([label, value]) => option(anchor, label, value));
  const offset = field(inspector, 'Ölçü çizgisi uzaklığı', 'input');
  offset.type = 'number';
  offset.min = -160;
  offset.max = 160;
  const selectionTools = html(inspector, 'div', null, 'measure-toolbar');
  const duplicate = button(selectionTools, 'Çoğalt', () => {
   if (selected < 0 || data.shapes.length >= 250) return;
   const shape = data.shapes[selected];
   mutate(shapes => {
    shapes.push(movedShape(shape, {x: 20, y: 20}, {x: 0, y: 0}));
    selected = shapes.length - 1;
   });
  });
  const flatten = [['Yatay hizala', 'y'], ['Dikey hizala', 'x']].map(([label, axis]) =>
   button(selectionTools, label, () => {
    const shape = data.shapes[selected];
    if (shape.points[0][axis === 'x' ? 'y' : 'x'] === shape.points[1][axis === 'x' ? 'y' : 'x']) return;
    const points = [shape.points[0], {...shape.points[1], [axis]: shape.points[0][axis]}];
    mutate(shapes => { shapes[selected] = {...shape, points}; });
   }));
  const apply = button(inspector, 'Uygula', applyLabel);
  inspector.addEventListener('submit', event => { event.preventDefault(); applyLabel(); });
  const setInk = button(inspector, 'Seçili rengi uygula', () => {
   if (selected < 0 || data.shapes[selected].color === data.color.hex) return;
   mutate(shapes => { shapes[selected] = { ...shapes[selected], color: data.color.hex }; });
  });
  const status = html(editor, 'p', loadFailed ? 'Önceki taslak açılamadı.' : 'Taslak bu tarayıcıya kaydedilir.', 'measure-hint');
  status.setAttribute('role', 'status');
  const download = button(commands, 'Çizimi SVG indir', exportDrawing);
  const exportNotice = html(editor, 'p', null, 'measure-export-status');
  exportNotice.hidden = true;
  exportNotice.setAttribute('role', 'status');
  let exportTimer = 0;
  function showExport(message, busy = false, error = false) {
   clearTimeout(exportTimer);
   download.disabled = busy;
   exportNotice.hidden = !message;
   exportNotice.textContent = message;
   exportNotice.dataset.error = String(error);
   if (message && !busy) exportTimer = setTimeout(() => {exportNotice.hidden = true;}, 6500);
  }
  window.showProfilXMeasureExport = (request, message, error) => {
   if (downloadRequest === request) showExport(message, false, error);
  };
  let downloadRequest;

  function save() {
   try {
    localStorage.setItem(storageKey, JSON.stringify(data));
    status.textContent = 'Taslak bu tarayıcıya kaydedildi.';
   } catch {
    status.textContent = 'Tarayıcı taslağı kaydedemedi. Çizimi SVG olarak indirebilirsin.';
   }
  }

  function chooseColor(color) {
   data.color = color;
   renderColor();
   save();
  }

  function renderColor() {
   colorSummary.textContent = 'Renk kartelası · ' + data.color.name;
   custom.value = data.color.hex;
   swatchButtons.forEach((choice, i) => choice.setAttribute('aria-pressed', String(palette[i][0] === data.color.name)));
  }

  function push(stack, shapes) {
   stack.push(shapes.slice());
   if (stack.length > 35) stack.shift();
  }

  function mutate(change) {
   push(undoStack, data.shapes);
   redoStack.length = 0;
   change(data.shapes);
   render();
   save();
  }

  function history(from, to) {
   if (!from.length) return;
   push(to, data.shapes);
   data.shapes = from.pop();
   selected = -1;
   resetGesture();
   save();
  }

  function setMode(next) {
   mode = next;
   if (next !== 'select') selected = -1;
   resetGesture();
  }

  function resetGesture() {
   path = [];
   preview = null;
   gesture = null;
   render();
  }

  function setZoom(value) {
   zoom = Math.min(3, Math.max(.75, value));
   drawing.style.width = zoom * 100 + '%';
   scale.textContent = Math.round(zoom * 100) + '%';
  }

  function drawPreview() {
   previewLayer.replaceChildren();
   if (preview) drawShape(previewLayer, preview);
   const points = path.length ? path : preview?.type === 'pen' ? preview.points.slice(0, 1) : [];
   for (const point of points) svg(previewLayer, 'circle', { cx: point.x, cy: point.y, r: 3, fill: '#007a97' });
   cancel.disabled = !path.length && !gesture;
   finish.disabled = mode !== 'polygon' || path.length < 2;
   close.disabled = mode !== 'polygon' || path.length < 3;
  }

  function render() {
   shapesLayer.replaceChildren();
   data.shapes.forEach((shape, index) => {
    const item = drawShape(shapesLayer, shape, index === selected);
    item.dataset.measureShape = index;
    if (shape.type !== 'text') {
     for (const stroke of [...item.children]) {
      if (stroke.localName === 'text' || stroke.localName === 'svg') continue;
      const target = stroke.cloneNode();
      target.setAttribute('stroke', 'transparent');
      target.setAttribute('stroke-width', '16');
      target.setAttribute('pointer-events', 'stroke');
      item.prepend(target);
     }
    }
   });
   const active = data.shapes[selected];
   if (active && active.type !== 'pen') {
    active.points.forEach((point, index) => {
     svg(shapesLayer, 'circle', {
      cx: point.x, cy: point.y, r: 7, fill: '#fafcfd', stroke: '#007a97', 'stroke-width': 2,
      'data-measure-shape': selected, 'data-measure-vertex': index
     });
    });
   }
   drawPreview();
   toolButtons.forEach((node, index) => node.setAttribute('aria-pressed', String(modes[index][0] === mode)));
   templateMode.setAttribute('aria-pressed', String(mode === 'template'));
   instruction.textContent = mode === 'template'
    ? 'Hazır çizimi yerleştirmek için iki karşı köşe seç veya köşeden köşeye sürükle.' : hint[mode];
   drawing.dataset.mode = mode;
   back.disabled = !undoStack.length;
   forward.disabled = !redoStack.length;
   remove.disabled = setInk.disabled = selected < 0;
   figures.replaceChildren();
   option(figures, 'Öğe seç', '');
   data.shapes.forEach((shape, index) => {
    const title = shape.type === 'template' && Object.hasOwn(templates, shape.template)
     ? templates[shape.template][0] : modes.find(([id]) => id === shape.type)?.[1] || 'Çizim';
    const label = shape.type === 'dimension' && shape.label ? ' · ' + format.format(Number(shape.label)) + ' mm' : '';
    option(figures, `${index + 1}. ${title}${label}`, String(index));
   });
   figures.value = selected < 0 ? '' : String(selected);
   const shape = data.shapes[selected];
   const editable = shape?.type === 'dimension' || shape?.type === 'text';
   duplicate.disabled = !shape || data.shapes.length >= 250;
   flatten.forEach(control => { control.disabled = !['line', 'dimension'].includes(shape?.type); });
   labelField.parentElement.hidden = size.parentElement.hidden = anchor.parentElement.hidden = apply.hidden = !editable;
   offset.parentElement.hidden = shape?.type !== 'dimension';
   size.value = editable ? fontSize(shape) : '';
   anchor.value = editable ? textAnchor(shape) : '';
   offset.value = shape?.type === 'dimension' ? shape.offset ?? 22 : '';
   labelField.parentElement.firstChild.textContent = shape?.type === 'dimension' ? 'Ölçü (mm)' : 'Çizimdeki yazı';
   labelField.inputMode = shape?.type === 'dimension' ? 'decimal' : 'text';
   labelField.value = editable ? shape.label : '';
  }

  function applyLabel() {
   const shape = data.shapes[selected];
   if (shape?.type !== 'dimension' && shape?.type !== 'text') return;
   const value = shape.type === 'dimension' ? millimetres(labelField.value) : labelField.value.trim();
   if (!value) {
    status.textContent = shape.type === 'dimension' ? 'Milimetre cinsinden geçerli bir ölçü gir.' : 'Çizime eklenecek yazıyı gir.';
    labelField.focus();
    return;
   }
   if (!size.reportValidity() || (shape.type === 'dimension' && !offset.reportValidity())) return;
   const next = {...shape, label: String(value), fontSize: fontSize({...shape, fontSize: size.value}), anchor: anchor.value};
   if (shape.type === 'dimension') next.offset = offset.value === '' ? 22 : Number(offset.value);
   mutate(shapes => { shapes[selected] = next; });
  }

  function deleteSelected() {
   if (selected < 0) return;
   mutate(shapes => { shapes.splice(selected, 1); selected = -1; });
  }

  function pointAt(event) {
   const point = drawing.createSVGPoint();
   point.x = event.clientX;
   point.y = event.clientY;
   const result = point.matrixTransform(drawing.getScreenCTM().inverse());
   const step = snap.getAttribute('aria-pressed') === 'true' ? 20 : 1;
   const clamp = (value, max) => Math.min(max, Math.max(0, Math.round(value / step) * step));
   return {x: clamp(result.x, stageWidth), y: clamp(result.y, stageHeight)};
  }

  const distance = (a, b) => Math.hypot(a.x - b.x, a.y - b.y);
  const makeShape = (type, points, closed = false) => ({
   type, points, closed, color: data.color.hex, label: '',
   ...(type === 'template' ? {template: templateChoice.value} : {})
  });

  function addShape(type, points, closed = false) {
   if (data.shapes.length >= 250) {
    status.textContent = 'Bu çizim 250 öğeye ulaştı. Yeni bir öğe eklemek için bir öğeyi sil.';
    return;
   }
   if (type === 'dimension' || type === 'text') mode = 'select';
   mutate(shapes => {
    shapes.push(makeShape(type, points, closed));
    selected = mode === 'select' ? shapes.length - 1 : -1;
   });
   if (mode === 'select') labelField.focus();
  }

  function finishPath(closed) {
   if (mode !== 'polygon' || path.length < (closed ? 3 : 2)) return;
   const points = path;
   resetGesture();
   addShape('polygon', points, closed);
  }

  drawing.addEventListener('pointerdown', event => {
   if (mode === 'pan' || !event.isPrimary || event.button !== 0 || gesture) return;
   const point = pointAt(event);
   let vertex;
   if (mode === 'select') {
    const hit = event.target.closest('[data-measure-shape]');
    selected = hit ? Number(hit.dataset.measureShape) : -1;
    vertex = hit?.dataset.measureVertex;
    render();
    if (!hit) return;
   }
   gesture = { id: event.pointerId, start: point, points: [point], vertex };
   drawing.setPointerCapture(event.pointerId);
   drawPreview();
  });

  function movedShape(shape, point, start, vertex) {
   if (vertex !== undefined) {
    const points = shape.points.map((original, index) => index === Number(vertex) ? point : original);
    if (['rect', 'ellipse', 'template'].includes(shape.type)) {
     if (Math.abs(points[0].x - points[1].x) < 3 || Math.abs(points[0].y - points[1].y) < 3) return shape;
    }
    if ((shape.type === 'line' || shape.type === 'dimension') && distance(points[0], points[1]) < 3) return shape;
    return { ...shape, points };
   }
   const xs = shape.points.map(p => p.x), ys = shape.points.map(p => p.y);
   const x = Math.max(-Math.min(...xs), Math.min(point.x - start.x, stageWidth - Math.max(...xs)));
   const y = Math.max(-Math.min(...ys), Math.min(point.y - start.y, stageHeight - Math.max(...ys)));
   return { ...shape, points: shape.points.map(p => ({ x: p.x + x, y: p.y + y })) };
  }

  drawing.addEventListener('pointermove', event => {
   if (mode === 'pan') return;
   const point = pointAt(event);
   if (!gesture || gesture.id !== event.pointerId) {
    if (path.length && (mode === 'polygon' || event.pointerType === 'mouse')) {
     preview = makeShape(mode, [...path, point]);
     drawPreview();
    }
    return;
   }
   if (mode === 'select') {
    preview = movedShape(data.shapes[selected], point, gesture.start, gesture.vertex);
   } else if (mode === 'pen') {
    if (gesture.points.length < 1000 && distance(gesture.points.at(-1), point) >= 2) gesture.points.push(point);
    preview = makeShape(mode, gesture.points);
   } else if (mode !== 'text') {
    const start = path.length ? path : [gesture.start];
    preview = makeShape(mode, [...start, point]);
   }
   drawPreview();
  });

  drawing.addEventListener('pointerup', event => {
   if (gesture?.id !== event.pointerId) return;
   const point = pointAt(event);
   const { start, points, vertex } = gesture;
   gesture = null;
   preview = null;
   if (mode === 'select') {
    if (distance(start, point) > 2) {
     const original = data.shapes[selected];
     const changed = movedShape(original, point, start, vertex);
     if (changed !== original) mutate(shapes => { shapes[selected] = changed; });
    }
   } else if (mode === 'text') {
    addShape(mode, [point]);
   } else if (mode === 'pen') {
    if (points.length < 1000 && distance(points.at(-1), point) >= 2) points.push(point);
    if (points.length > 1) addShape(mode, points);
   } else if (mode === 'polygon') {
    if (path.length >= 3 && distance(path[0], point) < 9) finishPath(true);
    else if (path.length < 250 && (!path.length || distance(path.at(-1), point) > 2)) path.push(point);
    preview = path.length > 1 ? makeShape(mode, path) : null;
   } else {
    const first = path[0] || start;
    const diagonal = ['rect', 'ellipse', 'template'].includes(mode);
    if (distance(first, point) > 3 && (!diagonal || (Math.abs(first.x - point.x) > 2 && Math.abs(first.y - point.y) > 2))) {
     path = [];
     addShape(mode, [first, point]);
    } else if (!path.length) {
     path = [first];
    }
   }
   drawPreview();
  });
  drawing.addEventListener('pointercancel', resetGesture);
  editor.addEventListener('keydown', event => {
   if (event.target.matches('input, textarea, select')) return;
   if (event.key === 'Escape') resetGesture();
   if (event.key === 'Delete' && selected >= 0) { event.preventDefault(); deleteSelected(); }
  });

  function exportDrawing() {
   const metadata = [];
   for (const [key, label] of infoFields) {
    const value = data.info[key]?.trim();
    if (value) metadata.push(label + ': ' + value);
   }
   metadata.push('Renk: ' + data.color.name + ' (' + data.color.hex + ')');
   const lines = metadata.flatMap(value => value.split(/\r?\n/).flatMap(line => line.match(/.{1,100}(?:\s|$)|.{1,100}/gu) || ['']));
   const pageHeight = stageHeight + 42 + lines.length * 23;
   const output = document.createElementNS(svgNS, 'svg');
   output.setAttribute('viewBox', `0 0 ${stageWidth} ${pageHeight}`);
   output.setAttribute('width', stageWidth);
   output.setAttribute('height', pageHeight);
   svg(output, 'rect', { width: stageWidth, height: pageHeight, fill: '#fafcfd' });
   prepareStage(output);
   const layer = svg(output, 'g', { 'font-family': 'system-ui, sans-serif' });
   data.shapes.forEach(shape => drawShape(layer, shape));
   lines.forEach((line, index) => svg(layer, 'text', { x: 20, y: stageHeight + 26 + index * 23, fill: '#182739', 'font-size': 15 }, line));
   const content = new XMLSerializer().serializeToString(output);
   const title = (data.info.title || 'OptiProfil-olcu').trim().replace(/[<>:"/\\|?*]/g, '-').slice(0, 90);
   const name = (title || 'OptiProfil-olcu') + '.svg';
   if (typeof window.ProfilX?.saveMeasureSvg === 'function') {
    downloadRequest = String(Date.now());
    showExport('SVG kaydediliyor…', true);
    try { window.ProfilX.saveMeasureSvg(downloadRequest, name, content); }
    catch { showExport('SVG kaydedilemedi. Yeniden deneyin.', false, true); }
    return;
   }
   try {
    const url = URL.createObjectURL(new Blob([content], {type:'image/svg+xml;charset=utf-8'}));
    const link = document.createElement('a');
    link.href = url;
    link.download = name;
    link.hidden = true;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 30000);
    showExport('SVG indirmesi başlatıldı · ' + name);
   } catch {
    showExport('SVG indirilemedi. Yeniden deneyin.', false, true);
   }
  }

  renderColor();
  render();
 }

 return { mount };
})();
