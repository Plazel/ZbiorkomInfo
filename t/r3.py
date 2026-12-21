from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch();pg=b.new_page(viewport={'width':1300,'height':900},timezone_id='Europe/Warsaw')
    for city in ('gda','tri'):
        pg.goto(f'http://localhost:8765/?miasto={city}');pg.wait_for_timeout(4000)
        for rid in ('kR3','kRE3','kRE31','kR31'):
            pg.evaluate(f"location.hash='#t{rid}-0-0'");pg.wait_for_timeout(2500)
            r=pg.evaluate("()=>{const s=[...document.querySelectorAll('.side tr.r')].map(e=>e.textContent.trim());return [location.hash,s.length,s[0],s[s.length-1],document.querySelector('#dirs')?.textContent.slice(0,80)]}")
            print(city,rid,r)
    b.close()
