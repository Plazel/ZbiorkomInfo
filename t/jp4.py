from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':900},timezone_id='Europe/Warsaw')
    pg.route('**/nominatim.openstreetmap.org/reverse*',lambda r:r.fulfill(status=200,content_type='application/json',body='{"address":{"road":"Wały Jagiellońskie","house_number":"2"}}'))
    pg.goto('http://localhost:8765/index.html?miasto=gda#polaczenia');pg.wait_for_timeout(5000)
    pg.evaluate("""()=>{jpSet('from',jpPoint(54.3655,18.6237,'Moja lokalizacja'));jpSet('to',jpPoint(54.3525,18.6490));}""")
    pg.wait_for_timeout(6000)
    print(pg.evaluate("()=>[JP.to.label,document.getElementById('jpTo').value,[...document.querySelectorAll('.jpDet [data-pt=to]')].map(e=>e.textContent)]"))
    b.close()
