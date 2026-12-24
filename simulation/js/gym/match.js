// Which animation belongs to a logged exercise? Works on the English id or the German name, then on the equipment.
import { EX, DB } from './exercises.js';
import { accessOf } from './gym.js';
/** [what it is called, animations in order of preference] - the first line that fits wins */
const MAP = [
  [/(bicycle|fahrrad)-crunch|heel-touch|fersentipp/, ['russian_twist', 'crunch']],
  [/leg-curl|beinbeuger/, ['rdl', 'rdl_lh', 'bruecke']],
  [/lunge|ausfallschritt/, ['ausfallschritt', 'bulgarisch', 'stepup']],
  [/crosstrainer|elliptical/, ['gehen', 'laufband', 'spinning']],
  [/stair|stepper/, ['stepup', 'gehen']],
  [/burpee/, ['bergsteiger', 'liegestuetz', 'kniebeuge_frei']],
  [/battle-?rope/, ['kb_swing', 'hampelmann']],
  [/sled-?push|schlitten/, ['gehen', 'laufband']],
  [/turkish|windmill|windm.hle/, ['kb_press', 'schulterdruecken']],
  [/wall-sit|wandsitz/, ['kniebeuge_frei', 'goblet']],
  [/dead-bug|scissor|pike|pull-in|klappmesser|knieanziehen/, ['beinheben', 'crunch', 'bergsteiger']],
  [/pull-through/, ['kb_swing', 'rdl', 'rdl_lh']],
  [/rack-pull/, ['kreuzheben', 'rdl_lh']],
  [/torso-rotation|rumpfrotation/, ['russian_twist', 'holzhacker']],
  [/cuban/, ['aufrecht', 'schulterdruecken']],
  [/floor-press|neck-press|jm-press|bodendr/, ['bankdruecken', 'bankdruecken_kh']],
  [/iron-cross/, ['seitheben']],
  [/tate-press/, ['trizeps_kopf', 'kickback']],
  [/pull-apart/, ['reverse_fly', 'facepull']],
  [/(external|internal)-rotation|(au.en|innen)rotation/, ['kabel_seitheben', 'facepull']],
  [/wrist|unterarm(roller|curl)/, ['curl_lh', 'bizepscurl']],
  [/reverse-?(fly|flies|pec)|reverse fly/, ['reverse_fly', 'facepull']],
  [/incline.*(fly|flies)|fliegende.*bank/, ['fliegende', 'kabel_fliegende']],
  [/incline.*row|rudern.*schr.gbank/, ['rudern', 'kb_rudern', 'kabel_rudern']],
  [/incline.*curl|schr.gbankcurl/, ['curl_sitzend', 'bizepscurl']],
  [/treadmill|laufband|running|jogging|laufen/, ['laufband', 'gehen']],
  [/farmer|carry|koffer/, ['farmers']],
  [/(?<!farmers-)walk(?!ing-lunge)|gehen(?!de)/, ['gehen', 'laufband']],
  [/jump-?rope|rope-?jump|skipping|seilspring|springseil/, ['seilspringen', 'hampelmann']],
  [/(?<!reverse-)bike|cycling|spinning|ergometer|fahrrad|rad(?!ius)/, ['spinning']],
  [/rowing-?machine|rower|ruderger|row-erg/, ['rudergeraet']],
  [/box-?jump|boxsprung|sprungbox/, ['boxsprung']],
  [/step-?up|aufsteige/, ['stepup', 'ausfallschritt']],
  [/kettlebell.*(swing|schwung)|swing/, ['kb_swing']],
  [/halo/, ['kb_halo']],
  [/kettlebell.*(press|dr.ck)/, ['kb_press']],
  [/kettlebell.*(row|rudern)/, ['kb_rudern']],
  [/kettlebell.*(deadlift|kreuzheben)/, ['kb_heben']],
  [/uppercut|haken/, ['haken', 'schattenboxen']],
  [/shadow|boxing|boxen|punch|heavy-?bag/, ['schattenboxen', 'haken', 'ausweichen', 'beinarbeit']],
  [/jumping-?jack|hampelmann/, ['hampelmann']],
  [/thruster/, ['thruster_lh', 'thruster']],
  [/clean|umsetzen|snatch|rei.en/, ['umsetzen', 'push_press']],
  [/push-?press|jerk|sto.en/, ['push_press', 'schulter_lh']],
  [/good-?morning/, ['good_morning', 'rdl_lh']],
  [/sumo.*(dead|kreuz)/, ['sumo_lh']],
  [/sumo|plie|adductor|adduktor/, ['sumo', 'sumo_lh']],
  [/calf|waden/, ['wadenheben', 'waden_rack']],
  [/bulgarian|bulgarisch/, ['bulgarisch', 'ausfallschritt']],
  [/lateral-lunge|side-lunge|seitlich.*ausfall|cossack|abduct|abdukt/, ['ausfall_seite', 'ausfallschritt']],
  [/lunge|ausfall|split-squat/, ['ausfallschritt', 'bulgarisch', 'stepup']],
  [/bench-dip|bankdips?|dips?$|dips?-/, ['dips', 'liegestuetz_box']],
  [/chest-?press|brustpresse/, ['brustpresse', 'bankdruecken']],
  [/dumbbell.*(bench|press.*chest)|kurzhantel.*bank/, ['bankdruecken_kh', 'bankdruecken']],
  [/bench-?press|bankdr|schr.gbankdr|incline.*press/, ['bankdruecken', 'bankdruecken_kh', 'brustpresse']],
  [/leg-?press|beinpresse/, ['beinpresse', 'kniebeuge']],
  [/(close|narrow|reverse|v-bar|eng).*(pull-?down|latz)|(pull-?down|latz).*(close|narrow|reverse|eng)/, ['latzug_eng', 'latzug']],
  [/pull-?down|latz/, ['latzug', 'latzug_eng', 'klimmzug']],
  [/pull-?up|chin-?up|klimmz/, ['klimmzug', 'latzug']],
  [/pull-?over|.berz.ge/, ['pullover', 'latzug_eng']],
  [/reverse-?(fly|flies|pec)|rear-delt|butterfly-reverse|reverse-butterfly/, ['reverse_fly', 'facepull']],
  [/low.*crossover|crossover.*(low|unten)/, ['crossover', 'kabel_fliegende']],
  [/crossover|cable.*fl(y|ies)|kabel.*fliegende/, ['kabel_fliegende', 'crossover', 'fliegende']],
  [/pec-?deck|butterfly|fl(y|ies|ye)|fliegende/, ['fliegende', 'kabel_fliegende']],
  [/face-?pull/, ['facepull', 'reverse_fly']],
  [/kickback/, ['kickback', 'trizeps_kabel']],
  [/skull|french|stirndr/, ['trizeps_lh', 'trizeps_kopf']],
  [/overhead.*(tricep|extension)|trizeps.*.ber.*kopf/, ['trizeps_kopf', 'trizeps_lh', 'trizeps_kabel']],
  [/triceps|trizeps|push-?down/, ['trizeps_kabel', 'trizeps_kopf', 'kickback', 'trizeps_lh', 'dips']],
  [/push-?up|liegest/, ['liegestuetz', 'liegestuetz_box']],
  [/plank|unterarmst/, ['plank']],
  [/mountain|bergsteig/, ['bergsteiger', 'liegestuetz']],
  [/russian|oblique|side-bend|seitlich.*bauch/, ['russian_twist', 'holzhacker', 'crunch']],
  [/leg-?raise|knee-?raise|beinheben|knieheben/, ['beinheben', 'crunch']],
  [/wood-?chop|holzhack|pallof|twist/, ['holzhacker', 'russian_twist']],
  [/hip-?thrust|glute|bridge|beckenheben|h.ftstrecken|h.fthe/, ['bruecke', 'rdl', 'rdl_lh']],
  [/superman|back-?extension|hyperext|r.ckenstreck/, ['superman', 'good_morning', 'rdl']],
  [/crunch|sit-?up|bauch|ab-/, ['crunch', 'beinheben', 'russian_twist']],
  [/romanian|rum.nisch|stiff-?leg|rdl/, ['rdl_lh', 'rdl', 'good_morning']],
  [/deadlift|kreuzheben/, ['kreuzheben', 'sumo_lh', 'rdl_lh', 'rdl', 'kb_heben']],
  [/upright|aufrecht/, ['aufrecht_lh', 'aufrecht']],
  [/seated-(cable-|machine-)?row|rudermaschine|cable.*row|kabelrudern|rudern.*kabel/, ['kabel_rudern', 'latzug_eng', 'rudern']],
  [/barbell-row|bent-over-row|langhantelrudern|t-?bar/, ['rudern_lh', 'rudern']],
  [/(^|-)rows?(-|\s|$)|rudern/, ['rudern', 'rudern_lh', 'kabel_rudern', 'kb_rudern', 'rudergeraet']],
  [/hammer/, ['hammercurl', 'bizepscurl']],
  [/cable.*curl|kabel.*curl|curl.*kabel/, ['kabel_curl', 'bizepscurl']],
  [/barbell.*curl|ez.*curl|langhantel.*curl|sz.*curl|preacher|scott/, ['curl_lh', 'bizepscurl']],
  [/concentration|konzentration|incline.*curl|seated.*curl|sitz.*curl/, ['curl_sitzend', 'bizepscurl']],
  [/(?<!leg-)curl(?!.*bein)|bizeps/, ['bizepscurl', 'hammercurl', 'curl_sitzend', 'curl_lh', 'kabel_curl']],
  [/arnold/, ['arnold', 'schulterdruecken']],
  [/seated.*(shoulder|overhead)|(schulterdr|shoulder).*sitz/, ['schulter_sitzend', 'schulterdruecken']],
  [/dumbbell-(shoulder|overhead)|kurzhantel.*schulter/, ['schulterdruecken', 'schulter_sitzend']],
  [/shoulder-press|overhead|military|schulterdr/, ['schulter_lh', 'schulter_rack', 'schulterdruecken', 'schulter_sitzend']],
  [/cable.*(lateral|raise)|kabel.*seithe|seithe.*kabel/, ['kabel_seitheben', 'seitheben']],
  [/front-?raise|frontheben/, ['frontheben', 'seitheben']],
  [/lateral|side-raise|seithe/, ['seitheben', 'kabel_seitheben']],
  [/shrug|schulterheben|nacken/, ['aufrecht', 'aufrecht_lh']],
  [/front-?squat|frontkniebeuge/, ['front_rack', 'front_lh', 'goblet']],
  [/goblet/, ['goblet', 'kb_goblet', 'kniebeuge']],
  [/dumbbell-squat|kurzhantel.*kniebeuge/, ['kniebeuge_kh', 'goblet']],
  [/squat|kniebeuge|leg-ext|beinstr/, ['kniebeuge', 'front_lh', 'kniebeuge_kh', 'goblet', 'kb_goblet', 'beinpresse', 'kniebeuge_frei']],
  [/leg-curl|beinbeug/, ['rdl', 'rdl_lh', 'bruecke']]
];
const BY_EQUIPMENT = {
  LANGHANTEL: ['langhantel', 'power_rack'],
  SZ_STANGE: ['langhantel'],
  SMITH: ['power_rack'],
  KURZHANTEL: DB,
  KABEL: ['kabelzug', 'latzug'],
  MASCHINE: ['brustpresse', 'latzug', 'beinpresse'],
  KETTLEBELL: ['kettlebells'],
  CARDIO: ['laufband', 'spinning_rad', 'rudergeraet'],
  KOERPERGEWICHT: ['matte', 'sprungbox', 'power_rack', 'boxring'],
  BAND: ['matte']
};
/** can this animation be shown with what stands in the gym? */
export function possible(gym, ex) {
  const ok = item => gym.items.some(o => o.item === item && (accessOf(gym, o) || {}).ok);
  if (ex.item && !ok(ex.item)) return false;
  if (ex.needBar && !gym.has('langhantel') && !gym.has('power_rack')) return false;
  if (ex.need && !ex.need.some(ok)) return false;
  return true;
}
export const wanted = t => {
  const s = `${t.exerciseId || ''} ${t.nameDe || ''}`.toLowerCase();
  for (const [re, l] of MAP) if (re.test(s)) return l;
  return [];
};
/** list of animations to try, best first */
export function choose(actor) {
  const { gym, training } = actor,
    all = Object.values(EX).filter(e => possible(gym, e)),
    work = all.filter(e => !e.warm && !e.pause),
    out = [];
  if (actor.force) return [EX[actor.force]];
  const shuffle = l => {
    l = [...l];
    for (let i = l.length - 1; i > 0; i--) {
      const j = Math.floor(actor.rnd() * (i + 1));
      [l[i], l[j]] = [l[j], l[i]];
    }
    return l;
  };
  const w = wanted(training)
    .map(id => EX[id])
    .filter(e => e && all.includes(e)); // warm-up first, except when the logged exercise can be shown right away
  if (!work.length || (actor.count === 0 && !w.length)) out.push(...shuffle(all.filter(e => e.warm && e.id !== actor.last)).slice(0, work.length ? 1 : 9));
  const eq = BY_EQUIPMENT[training.equipment] || [];
  if (actor.count > 0 && actor.count % 4 === 0) out.push(...all.filter(e => e.pause));
  const other = shuffle(work.filter(e => e.id !== actor.last));
  other.sort((a, b) => (eq.includes(b.item) || (b.need || []).some(n => eq.includes(n)) ? 1 : 0) - (eq.includes(a.item) || (a.need || []).some(n => eq.includes(n)) ? 1 : 0));
  if (w.length && actor.last !== w[0].id) out.push(...w);
  else if (w.length) out.push(...shuffle(work.filter(e => !w.includes(e))), ...w);
  return [...out, ...other, ...shuffle(all)];
}
