const fs=require('fs'),vm=require('vm'),assert=require('assert');
const src=fs.readFileSync('FARO_Asuntos_M2_boceto.html','utf8');
const elements={content:{innerHTML:'',scrollIntoView(){}},scenario:{value:'normal'},scaleLabel:{textContent:'100%'}};
const context=vm.createContext({document:{getElementById:id=>elements[id],documentElement:{dataset:{theme:'dark'},style:{}}},window:{scrollTo(){}}});
vm.runInContext(src.split('<script>')[1].split('</script>')[0],context);
const get=()=>elements.content.innerHTML;
assert(get().includes('priority-dot high')&&get().includes('priority-dot normal')&&get().includes('priority-dot low'));
for (let i=1;i<=3;i++){vm.runInContext('detail('+i+')',context);assert(get().includes('priority-dot '+['high','normal','low'][i-1]));}
for(const val of ['denied','error','empty']){elements.scenario.value=val;vm.runInContext('home()',context);assert(!get().includes('Reclamo de una compra')&&!get().includes('priority-dot high'));}
elements.scenario.value='normal';vm.runInContext("tab='done';home()",context);assert(get().includes('Actualizar datos de contacto')&&!get().includes('Reclamo de una compra'));
vm.runInContext("theme();scale()",context);assert.equal(context.document.documentElement.dataset.theme,'light');assert.equal(elements.scaleLabel.textContent,'200%');
console.log('PASS smoke de modelo visual: 3 prioridades; detalle exacto; denegado/error/vacío; resueltos; tema y escala.');
