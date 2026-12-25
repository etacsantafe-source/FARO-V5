const fs=require('fs'),vm=require('vm'),assert=require('assert');
class El{constructor(){this.hidden=false;this.children=[];this.dataset={};this.style={};this.attrs={};this.textContent=''}replaceChildren(){this.children=[]}append(...x){this.children.push(...x)}setAttribute(k,v){this.attrs[k]=v}}
const nodes={};const q=id=>nodes[id]??=new El();const filters=['all','attention','info'].map(f=>Object.assign(new El(),{dataset:{filter:f}}));
const document={getElementById:q,createElement:()=>new El(),querySelectorAll:()=>filters,documentElement:new El()};
const html=fs.readFileSync(__dirname+'/FARO_Avisos_M1_prototipo.html','utf8');
vm.runInNewContext(html.match(/<script>([\s\S]*?)<\/script>/)[1],{document});
assert(!q('denied').hidden && q('authorized').hidden);
q('grant').onclick();assert(!q('authorized').hidden);assert.equal(q('list').children.length,3);
filters[1].onclick();assert.equal(q('list').children.length,2);filters[2].onclick();assert.equal(q('list').children.length,1);filters[0].onclick();assert.equal(q('list').children.length,3);
q('summary-btn').onclick();assert(!q('summary').hidden);assert(q('summary').textContent.includes('2 requieren atención'));
q('revoke').onclick();assert(q('authorized').hidden);assert(q('summary').hidden);assert.equal(q('list').children.length,0);assert.equal(q('n-attention').textContent,'');
q('empty').onclick();assert(q('list-empty').textContent.includes('No hay avisos abiertos'));
q('partial').onclick();assert(q('coverage').textContent.includes('Cobertura parcial'));
q('theme').onclick();assert.equal(document.documentElement.dataset.theme,'dark');
q('font').onclick();assert.equal(document.documentElement.style.fontSize,'32px');
console.log('M1 Node VM PASS: denial, admission mock, filters, summary, revocation, authorized empty, partial, theme, font toggle; no browser layout or Android execution');
