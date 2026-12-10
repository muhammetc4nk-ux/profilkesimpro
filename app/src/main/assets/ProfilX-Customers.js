/* Private, account-scoped customer cards shared by the Android and web workspaces. */
const ProfilXCustomers = (() => {
 const $ = id => document.getElementById(id);
 const fields = ['firstName','lastName','phone','address','workNote'];
 const directories = new Map([
  ['customers',{title:'Müşterilerimiz',plural:'Müşteriler',item:'Müşteri',name:'Ad',search:'Ad, soyad veya telefon'}],
  ['glass-firms',{title:'Cam Firmalarımız',plural:'Cam firmaları',item:'Firma',name:'Firma adı',search:'Firma adı veya telefon'}],
  ['zip-firms',{title:'ZIP Perde Firmalarımız',plural:'ZIP perde firmaları',item:'Firma',name:'Firma adı',search:'Firma adı veya telefon'}],
  ['screen-firms',{title:'Sineklik Firmalarımız',plural:'Sineklik firmaları',item:'Firma',name:'Firma adı',search:'Firma adı veya telefon'}],
  ['suppliers',{title:'Malzeme Tedarikçimiz',plural:'Malzeme tedarikçileri',item:'Tedarikçi',name:'Tedarikçi adı',search:'Tedarikçi adı veya telefon'}],
  ['dealers',{title:'Bayilerimiz',plural:'Bayiler',item:'Bayi',name:'Bayi adı',search:'Bayi adı veya telefon'}]
 ]);
 let directory='customers';
 const labels=()=>directories.get(directory);
 const company=()=>directory!=='customers';
 const errors = {
  400:'Ad ve telefon bilgilerini kontrol edin.',
  401:'Kayıtlara erişmek için OptiProfil hesabınızla giriş yapın.',
  403:'OptiProfil oturumu doğrulanamadı.',
  404:'Kayıtlı müşteri bulunamadı.',
  409:'Kayıt başka bir cihazda güncellendi. Listeyi yenileyip yeniden açın.',
  413:'Kayıt bilgileri çok uzun.',
  429:'Çok sık kayıt yapıldı. Bir süre sonra tekrar deneyin.',
  503:'Kayıt sunucusu şu anda kullanılamıyor.',
  507:'Hesabınızın kayıt kapasitesi doldu.'
 };
 const requests = new Map();
 let seq=0, listTicket=0, searchTimer, draft=null, visible=false, offset=0, saving=false;

 function phoneNumber(raw) {
  if(!raw)return '';
  if(!/^[+0-9 ()-]+$/.test(raw))return null;
  let phone=raw.replace(/[ ()-]/g,'').replace(/^00/,'+');
  if(/^0?[2-58][0-9]{9}$/.test(phone))phone='+90'+phone.slice(-10);
  if(/^90[2-58][0-9]{9}$/.test(phone))phone='+'+phone;
  return /^\+[1-9][0-9]{7,14}$/.test(phone)&&(!phone.startsWith('+90')||/^\+90[2-58][0-9]{9}$/.test(phone))?phone:null;
 }
 function make(tag,text,parent,className) {
  const node=document.createElement(tag);
  if(text!=null)node.textContent=text;
  if(className)node.className=className;
  parent?.append(node);
  return node;
 }
 function endpoint(data) {
  if(window.ProfilX?.customerRequest)return new Promise((resolve,reject)=>{
   const id=String(++seq);
   const timer=setTimeout(()=>{requests.delete(id);reject(Error('Kayıt sunucusu zamanında yanıt vermedi.'));},90000);
   requests.set(id,(value,error)=>{
    clearTimeout(timer);
    if(error)reject(Error(error));else resolve(value);
   });
   window.ProfilX.customerRequest(id,JSON.stringify(data));
  });
  return fetch('/api/customers',{method:'POST',credentials:'same-origin',
   headers:{'Content-Type':'application/json'},body:JSON.stringify(data)}).then(response=>{
    if(!response.ok)throw Error(errors[response.status]||'Kayıt sunucusu yanıt veremedi.');
    return response.json();
  });
 }
 function response(id,value,error) {
  const handler=requests.get(id);
  if(handler){requests.delete(id);handler(value,error);}
 }
 function uuid() {
  if(crypto.randomUUID)return crypto.randomUUID();
  const bytes=crypto.getRandomValues(new Uint8Array(16));
  bytes[6]=bytes[6]&15|64;bytes[8]=bytes[8]&63|128;
  const str=Array.from(bytes,n=>n.toString(16).padStart(2,'0')).join('');
  return [str.slice(0,8),str.slice(8,12),str.slice(12,16),str.slice(16,20),str.slice(20)].join('-');
 }
 function chat(customer,parent) {
  const phone=phoneNumber(customer.phone);
  if(!phone)return;
  const link=make('a',null,parent,'customer-whatsapp');
  link.href='https://wa.me/'+phone.slice(1);link.target='_blank';
  link.rel='noopener noreferrer';link.referrerPolicy='no-referrer';
  link.setAttribute('aria-label',customer.firstName+' ile WhatsApp sohbeti aç');
  const ns='http://www.w3.org/2000/svg', icon=document.createElementNS(ns,'svg');
  icon.setAttribute('viewBox','0 0 24 24');icon.setAttribute('aria-hidden','true');
  const bubble=document.createElementNS(ns,'path');
  bubble.setAttribute('d','M12 3a9 9 0 0 0-7.8 13.5L3 21l4.7-1.2A9 9 0 1 0 12 3Z');
  bubble.setAttribute('fill','none');bubble.setAttribute('stroke','currentColor');bubble.setAttribute('stroke-width','1.7');
  const handset=document.createElementNS(ns,'path');
  handset.setAttribute('d','M8.4 7.2c-.7.2-1 1.1-.9 1.8.4 3.3 3.2 6.6 6.9 7.1.8.1 1.8-.6 1.9-1.4.1-.3-.3-.6-.7-.8l-1.4-.7c-.4-.2-.7 0-1 .5-.2.3-.5.4-.8.2-1.2-.5-2.1-1.5-2.8-2.7-.1-.3 0-.5.2-.7.3-.3.5-.7.3-1.1l-.7-1.5c-.2-.4-.6-.8-1-.7Z');
  handset.setAttribute('fill','currentColor');icon.append(bubble,handset);link.append(icon);
  make('span','WhatsApp',link);
  if(window.ProfilX?.openCustomerWhatsApp)link.onclick=event=>{
   event.preventDefault();window.ProfilX.openCustomerWhatsApp(phone.slice(1));
  };
 }
 function card(customer) {
  const item=make('article',null,$('customerList'),'customer-card');
  const head=make('div',null,item,'customer-card-head');
  make('h3',[customer.firstName,customer.lastName].filter(Boolean).join(' '),head);
  const edit=make('button','Düzenle',head);edit.type='button';
  edit.onclick=()=>{if(!saving)editCustomer(customer);};
  const contact=make('div',null,item,'customer-contact');
  if(customer.phone)make('span',customer.phone,contact);
  chat(customer,contact);
  if(customer.address){make('h4','Adres',item);make('p',customer.address,item,'customer-multiline');}
  if(!company()){
   make('h4','Yapılacak iş',item);
   make('p',customer.workNote||'İş notu eklenmedi.',item,'customer-multiline');
  }
 }
 async function list(append=false) {
  const current=++listTicket,search=$('customerSearch').value.trim(),start=append?offset:0;
  $('customerMore').disabled=true;
  $('customerListStatus').textContent=labels().plural+' yükleniyor…';
  try {
   const result=await endpoint({action:'list',directory,search,offset:start});
   if(current!==listTicket||!visible)return;
   if(!append)$('customerList').replaceChildren();
   result.customers.forEach(card);
   offset=start+result.customers.length;
   $('customerMore').hidden=!result.more;
   $('customerListStatus').textContent=offset?'':search?'Aramanıza uygun kayıt bulunamadı.':'Henüz '+labels().item.toLocaleLowerCase('tr')+' kaydı yok.';
  } catch(error) {
   if(current!==listTicket||!visible)return;
   $('customerListStatus').textContent=error.message;
  } finally {
   if(current===listTicket)$('customerMore').disabled=false;
  }
 }
 function field(name) {return $('customerForm').elements.namedItem(name);}
 function editCustomer(customer=null) {
  draft=customer||{id:uuid(),revision:0};
  $('customerFormTitle').textContent=customer?labels().item+' kaydını düzenle':'Yeni '+labels().item.toLocaleLowerCase('tr');
  for(const name of fields)field(name).value=customer?.[name]||'';
  $('customerEditStatus').textContent='';
  $('customerEditor').hidden=false;
  field('firstName').focus();
 }
 function cancel() {
  draft=null;
  $('customerEditor').hidden=true;
  $('customerForm').reset();
  $('customerEditStatus').textContent='';
 }
 async function save(event) {
  event.preventDefault();
  if(!draft||saving)return;
  const data=Object.fromEntries(fields.map(name=>[name,field(name).value.trim()]));
  const phone=phoneNumber(data.phone);
  if(!data.firstName||phone===null){
   $('customerEditStatus').textContent=!data.firstName?labels().item+' adını girin.':'Geçerli bir telefon numarası girin.';
   field(!data.firstName?'firstName':'phone').focus();
   return;
  }
  saving=true;
  const current=draft;
  $('customerFormFields').disabled=true;
  $('customerAdd').disabled=true;
  $('customerEditStatus').textContent=labels().item+' kaydediliyor…';
  try {
   await endpoint({...data,phone,action:'save',directory,id:current.id,revision:current.revision});
   if(draft!==current||!visible)return;
   cancel();$('customerSearch').value='';
   $('customerNotice').textContent=labels().item+' kaydedildi.';
   await list();
  } catch(error) {
   if(draft===current&&visible)$('customerEditStatus').textContent=error.message;
  } finally {
   saving=false;
   $('customerFormFields').disabled=false;
   $('customerAdd').disabled=false;
  }
 }
 function init() {
  $('customerAdd').onclick=()=>editCustomer();
  $('customerCancel').onclick=cancel;
  $('customerForm').onsubmit=save;
  $('customerRefresh').onclick=()=>{clearTimeout(searchTimer);list();};
  $('customerMore').onclick=()=>list(true);
  $('customerSearch').oninput=()=>{
   ++listTicket;
   $('customerMore').disabled=true;
   clearTimeout(searchTimer);
   searchTimer=setTimeout(()=>list(),250);
  };
 }
 function open(key='customers'){
  directory=directories.has(key)?key:'customers';
  clearTimeout(searchTimer);
  visible=true;offset=0;cancel();
  const info=labels();
  $('pageTitle').textContent=info.title;
  $('customerSearchLabel').textContent=info.item+' ara';
  $('customerSearch').placeholder=info.search;
  $('customerAdd').textContent=info.item+' ekle';
  $('customerSave').textContent=info.item+' kaydet';
  $('customerNameLabel').textContent=info.name;
  $('customerList').setAttribute('aria-label',info.title);
  for(const id of ['customerLastNameGroup','customerAddressGroup','customerWorkNoteGroup'])$(id).hidden=company();
  $('customerNotice').textContent='';
  $('customerSearch').value='';
  $('customerList').replaceChildren();
  $('customerMore').hidden=true;
  list();
 }
 function leave(){
  visible=false;++listTicket;clearTimeout(searchTimer);cancel();
  $('customerList').replaceChildren();
 }
 function findCustomers(search=''){return endpoint({action:'list',directory:'customers',search,offset:0});}
 function getCustomer(id){return endpoint({action:'get',directory:'customers',id}).then(result=>result.customer);}
 return {init,open,leave,response,findCustomers,getCustomer};
})();
