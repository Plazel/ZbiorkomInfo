// Ślepe dojazdy (linia zawraca tą samą drogą): czubek ma kończyć się na znaku przystanku tej linii, a nie przed nim albo za nim (28.12.2026: 18 we Frankfurcie, 43 w Ostrawie).
//   node t/czubki.mjs [katalog=data/schemat] [próg w jednostkach=6]
import fs from 'node:fs';import {czubki} from '../schematy.mjs';const K=process.argv[2]||new URL('../data/schemat',import.meta.url).pathname,PR=+process.argv[3]||6;let zw=0;const Z={};
for(const f of fs.readdirSync(K).filter(f=>/_.*\.json$/.test(f)).sort()){const D=JSON.parse(fs.readFileSync(K+'/'+f));if(!D.L)continue;const o=czubki(D,PR);zw+=o.n;if(o.length)Z[f.slice(0,-5)]=o}
console.log('zawrotek',zw,'z czubkiem dalej niż',PR,'od znaku:',Object.values(Z).flat().length,'w plikach',Object.keys(Z).length);Object.entries(Z).forEach(([f,o])=>console.log(f.padEnd(16),[...new Set(o)].join('; ').slice(0,300)))
