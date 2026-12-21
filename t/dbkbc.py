from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':900});errs=[];pg.on('pageerror',lambda e:errs.append(str(e)))
    jc=lambda q:pg.evaluate('q=>document.querySelector(q).click()',q)
    pg.goto('http://localhost:8765/?miasto=gda#dboard');pg.wait_for_timeout(5000);pg.evaluate("()=>{try{openTool('dbd')}catch(e){}}");pg.wait_for_timeout(1500)
    jc('#tdDbd [data-kb="top"]');pg.wait_for_timeout(300)
    k=lambda: pg.evaluate("()=>[...document.querySelectorAll('#dbdKb [data-kc]')].slice(0,4).map(b=>b.dataset.kc).join('')")
    v=lambda: pg.evaluate("document.querySelector('#tdDbd [data-di=top]').value")
    pg.evaluate("()=>{const i=document.querySelector('#tdDbd [data-di=top]');i.focus();i.setSelectionRange(0,0)}")
    jc('#dbdKb [data-ksh]');print('shift',k());jc('#dbdKb [data-kc="Ž"]');print('after',k(),v(),pg.evaluate("document.activeElement.dataset.di"))
    jc('#dbdKb [data-kcp]');print('caps',k());jc('#dbdKb [data-kc="Ž"]');jc('#dbdKb [data-kc="Á"]');print('after2',k(),v())
    pg.query_selector('#dbdKb').screenshot(path='/tmp/t/dbkbc.png')
    jc('#dbdKb [data-kcp]');print('off',k());print(errs);b.close()
