from pathlib import Path
from playwright.sync_api import sync_playwright
p=Path(__file__).resolve().parent
with sync_playwright() as v:
 b=v.chromium.launch(executable_path='/usr/bin/chromium',args=['--no-sandbox'])
 page=b.new_page(viewport={'width':390,'height':844},device_scale_factor=2)
 page.goto((p/'FARO_Avisos_M1_prototipo.html').as_uri())
 assert page.locator('#denied').is_visible() and not page.locator('#authorized').is_visible()
 page.locator('#grant').click()
 assert page.locator('#list article').count()==3
 page.locator('[data-filter=attention]').click();assert page.locator('#list article').count()==2
 page.locator('[data-filter=info]').click();assert page.locator('#list article').count()==1
 page.locator('[data-filter=all]').click()
 page.locator('#summary-btn').click();assert '2 requieren atención' in page.locator('#summary').inner_text()
 page.locator('#revoke').click();assert page.locator('#list article').count()==0 and not page.locator('#summary').is_visible() and page.locator('#n-attention').inner_text()==''
 page.locator('#empty').click();assert 'No hay avisos abiertos' in page.locator('#list-empty').inner_text()
 page.locator('#partial').click();assert 'Cobertura parcial' in page.locator('#coverage').inner_text()
 page.locator('#font').click();assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
 page.locator('#font').click();page.locator('#grant').click()
 page.evaluate("document.documentElement.dataset.capture='true'")
 for theme in ('light','dark'):
  page.evaluate('(t)=>document.documentElement.dataset.theme=t',theme)
  page.screenshot(path=str(p/f'FARO_Avisos_M1_{theme}.png'),full_page=True)
 page.evaluate("document.documentElement.dataset.capture='false'")
 page.locator('#revoke').click()
 page.evaluate("document.documentElement.dataset.capture='true'")
 page.screenshot(path=str(p/'FARO_Avisos_M1_denegado.png'),full_page=True)
 b.close()
print('M1 browser smoke PASS: initial denial, grant/demo, three filters, explicit summary, revocation, complete empty, partial, font200 no horizontal overflow, themes')
