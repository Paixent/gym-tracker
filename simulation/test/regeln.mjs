import fs from 'fs';import assert from 'assert';
import { setCatalog, search, byName, exercise, groupOf } from '../js/catalog.js';
import { demoState } from '../js/demo.js';import * as R from '../js/rules.js';
const d=JSON.parse(fs.readFileSync(new URL('../data/exercises.json',import.meta.url)));setCatalog(Array.isArray(d)?d:d.exercises);
const s=demoState();const oct=s.workouts.filter(w=>w.date>='2026-10-01');
const want={1:2,3:1,5:3,7:2,9:3,11:1,12:2,19:1,21:2,23:3,26:3,28:2};
console.log('Trainings',s.workouts.length,'Coins',R.balance(s),'verdient',s.coins.filter(c=>c.amount>0).reduce((a,c)=>a+c.amount,0),'Serie',R.streak(s),'Woche',R.weekVisits(s,s.day));
for(const w of oct){const l=R.level(s,w);if(l!==want[+w.date.slice(8)])console.log('Stufe weicht ab',w.date,l,want[+w.date.slice(8)])}
const l=s.workouts.at(-1);console.log(l.title,R.volume(l),R.doneSets(l),R.records(s,l));
console.log(R.series(s,byName('barbell-bench-press')).map(x=>x.v.toFixed(1)).join(' '));
console.log(R.muscleSets(s,'2026-10-19','2026-10-25',exercise,groupOf));
for(const q of['bench press','bankdrucken','bankdrüken','schrag','kniebeugen','latzihen','brust kabel','bizeps','klimzüge','trizeps'])console.log(q,'->',search(q).slice(0,3).map(e=>e.nameDe).join(' | '));
let t=performance.now();for(let i=0;i<100;i++)search('bankdrüken');console.log('Suche',((performance.now()-t)/100).toFixed(2),'ms bei',d.length||d.exercises.length);
