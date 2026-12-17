/* قلب الحسابات والبيانات: واحد لكل الأنشطة. مفيش فيه أي واجهة، ويتجرب بـnode. */
(function (root) {
  'use strict';
  const S = root.ODY_SCHEMA || require('./schema.js');
  const { UNITS, SECTIONS, ACTIVITIES } = S;
  const O = {};
  const fail = (m) => { throw new Error(m); };
  const isNum = (n) => typeof n === 'number' && Number.isFinite(n);
  const round2 = (n) => Math.round((n + Number.EPSILON) * 100) / 100;
  const round3 = (n) => Math.round((n + Number.EPSILON) * 1000) / 1000;
  const LIM = { money: 10000000, qty: 1000000, gram: 5000 };
  const METHODS = ['كاش', 'فودافون كاش', 'إنستاباي', 'فيزا', 'آجل'];
  const PERMS = ['sell', 'cheque', 'return', 'return.override', 'receive', 'stock.edit', 'reports', 'collect', 'credit.override', 'session.cancel', 'table.void', 'gold.price', 'scrap.buy'];
  const DEFAULT_EMP = { sell: true, return: true };
  O.METHODS = METHODS; O.PERMS = PERMS; O.round2 = round2; O.LIM = LIM;

  /* ---------- وقت ويوم تجاري ---------- */
  O.localDate = (ts, offMin) => new Date(ts + offMin * 60000).toISOString().slice(0, 10);
  O.workDay = (ts, closeHour, offMin) => O.localDate(ts - (closeHour || 0) * 3600000, offMin || 0);
  const now = (db) => db.clock();
  const today = (db) => O.localDate(now(db), db.tz);
  const wday = (db, ts) => O.workDay(ts, db.shop.settings.closeHour, db.tz);

  /* ---------- قاعدة البيانات ---------- */
  O.defaultSettings = (act) => ({
    closeHour: (act === 'play' || act === 'restaurant') ? 5 : 0, returnDays: 14, taxOn: false, taxPct: 14, taxInclusive: false,
    serviceOn: true, servicePct: (ACTIVITIES[act] && ACTIVITIES[act].servicePct) || 0, looseOn: false, goldG24: 5400, varianceCap: 50, chequesOn: false
  });
  O.createDb = (o) => {
    const a = ACTIVITIES[o.activity]; if (!a) fail('نشاط غير معروف');
    const db = { clock: o.clock || (() => Date.now()), tz: o.tz == null ? 0 : o.tz,
      shop: { name: (o.shopName || '').trim() || 'محلي', activity: o.activity, settings: O.defaultSettings(o.activity) },
      users: [ { id: 1, name: 'المدير', role: 'manager', pin: '1111', perms: {} },
               { id: 2, name: 'كاشير', role: 'employee', pin: '2222', perms: Object.assign({}, DEFAULT_EMP) } ],
      items: [], moves: [], batches: {}, rolls: [], serials: {}, invoices: [], shifts: [], drawer: [], customers: [], ledger: [],
      sessions: [], checks: {}, tickets: [], preorders: [], workorders: [], scrapBuys: [], cheques: [],
      seq: { item: 0, move: 0, inv: 1000, shift: 0, batch: 0, roll: 0, cust: 0, sess: 0, tkt: 0, pre: 0, wo: 0, chq: 0 } };
    if (a.features.includes('sessions')) db.rooms = a.rooms.map(r => Object.assign({}, r));
    return db;
  };
  O.can = (user, perm) => !!user && (user.role === 'manager' || user.perms[perm] === true);
  const need = (user, perm, msg) => { if (!O.can(user, perm)) fail(msg || 'مش من صلاحياتك'); };
  O.chequesAllowed = (db) => ACTIVITIES[db.shop.activity].cheques === true;
  O.availableMethods = (db) => METHODS.concat(O.chequesAllowed(db) && db.shop.settings.chequesOn ? ['شيك'] : []);
  O.setPerm = (db, by, userId, perm, val) => {
    need(by, 'stock.edit', 'تعديل الصلاحيات للمدير بس');
    const u = db.users.find(x => x.id === userId); if (!u || u.role === 'manager') fail('مستخدم غير صالح');
    if (!PERMS.includes(perm)) fail('صلاحية غير معروفة');
    u.perms[perm] = !!val;
  };
  O.updateSettings = (db, user, patch) => {
    need(user, 'stock.edit', 'الإعدادات للمدير بس');
    const s = db.shop.settings;
    for (const [k, v] of Object.entries(patch)) {
      if (!(k in s)) fail('إعداد غير معروف: ' + k);
      if (typeof s[k] === 'boolean' && typeof v !== 'boolean') fail('قيمة غير صالحة: ' + k);
      if (k === 'chequesOn' && v === true && !O.chequesAllowed(db)) fail('الشيكات مش متاحة في نشاط ' + ACTIVITIES[db.shop.activity].noun);
      if (typeof s[k] === 'number' && !(isNum(v) && v >= 0 && v <= 1e6)) fail('قيمة غير صالحة: ' + k);
      if (k === 'closeHour' && !(Number.isInteger(v) && v >= 0 && v <= 12)) fail('ساعة قفل اليوم من ٠ إلى ١٢');
      s[k] = v;
    }
  };

  /* ---------- خطة نموذج الصنف (المصدر الوحيد لقرار ظهور الأقسام) ---------- */
  O.unitsFor = (act, st) => { const a = ACTIVITIES[act]; let u = a.units.slice(); if (a.optionalUnits && st && st.looseOn) u = u.concat(a.optionalUnits); return u; };
  O.formPlan = (act, st) => {
    const a = ACTIVITIES[act]; st = st || O.defaultSettings(act);
    const ids = ['basic'];
    if (a.sections.includes('unit')) ids.push('unit');
    if (!a.noSalePrice) ids.push('pricing');
    for (const s of a.sections) if (s !== 'unit') ids.push(s);
    if (st.taxOn && !a.noTax) ids.push('tax');
    if (!a.noSalePrice) ids.push('stock');
    ids.push('notes');
    return ids.map(id => {
      const def = SECTIONS[id];
      const fields = def.fields.map(f => {
        const g = Object.assign({}, f);
        if (f.type === 'unit') g.options = O.unitsFor(act, st);
        if (f.id === 'tierPrices') g.labels = a.tiers;
        if (f.id === 'pricedSizes') g.labels = a.sizeNames || null;
        return g;
      });
      return { id, label: def.label, fields };
    });
  };
  O.fieldIds = (act, st) => { const s = new Set(); for (const sec of O.formPlan(act, st)) for (const f of sec.fields) s.add(f.id); return s; };
  O.sectionIds = (act, st) => O.formPlan(act, st).map(s => s.id);
  O.visible = (f, item) => {
    if (!f.showIf) return true;
    return Object.entries(f.showIf).every(([k, v]) => Array.isArray(v) ? v.includes(item[k]) : item[k] === v);
  };
  O.sectionHidden = (id, item) => (id === 'stock' && (item.isService || item.madeInShop)) || (id === 'packs' && item.isService);

  /* ---------- مراجعة الصنف ---------- */
  const SYS = new Set(['id', 'type', 'createdTs', 'archived']);
  const dec = (n, k) => Math.abs(n * 10 ** k - Math.round(n * 10 ** k)) < 1e-9;
  const cleanList = (v) => (Array.isArray(v) ? v : String(v == null ? '' : v).split(/[,،]/)).map(x => String(x).trim()).filter(Boolean);
  O.normItem = (act, item) => {
    const it = Object.assign({}, item);
    if (!it.unit) it.unit = 'piece';
    for (const k of ['sizes', 'colors', 'models']) if (k in it) it[k] = cleanList(it[k]);
    if (typeof it.name === 'string') it.name = it.name.trim();
    if (typeof it.barcode === 'string') it.barcode = it.barcode.trim();
    if (act === 'clothes') { if (!it.sizes || !it.sizes.length) it.sizes = ['حر']; if (!it.colors || !it.colors.length) it.colors = ['أساسي']; }
    return it;
  };
  O.checkItem = (db, raw, opt) => {
    const act = db.shop.activity, st = db.shop.settings, a = ACTIVITIES[act];
    const it = O.normItem(act, raw), ids = O.fieldIds(act, st);
    for (const k of Object.keys(it)) if (!ids.has(k) && !SYS.has(k) && k !== 'unit') fail('الحقل «' + k + '» مش من حقول نشاط ' + a.noun);
    const units = O.unitsFor(act, st);
    if (!units.includes(it.unit)) fail('الوحدة «' + (UNITS[it.unit] || it.unit) + '» مش من وحدات نشاط ' + a.noun);
    if (!it.name) fail('اكتب اسم الصنف');
    if (it.name.length > 80) fail('الاسم طويل');
    if (!it.group || String(it.group).length > 40) fail('اختار القسم');
    const money = (k, req, pos) => { const v = it[k]; if (v == null || v === '') { if (req) fail('اكتب ' + k); return; }
      if (!isNum(v) || v < 0 || v > LIM.money) fail('قيمة غير صالحة في «' + k + '»'); if (pos && v <= 0) fail('سعر البيع لازم يكون أكبر من صفر'); };
    const svc = !!it.isService;
    if (!a.noSalePrice) { money('salePrice', true, true); money('buyPrice', false); }
    if (it.taxPct != null && !(isNum(it.taxPct) && it.taxPct >= 0 && it.taxPct <= 100)) fail('نسبة الضريبة من ٠ إلى ١٠٠');
    if (it.openQty != null) {
      if (!isNum(it.openQty) || it.openQty < 0 || it.openQty > LIM.qty) fail('الكمية الافتتاحية غير صالحة');
      if (it.unit === 'piece' && !Number.isInteger(it.openQty)) fail('القطع كمية صحيحة');
      if (!dec(it.openQty, 3)) fail('الكمية بحد أقصى ٣ خانات عشرية');
    }
    if (it.minQty != null && (!isNum(it.minQty) || it.minQty < 0)) fail('حد إعادة الطلب غير صالح');
    if (it.perPack != null && (!Number.isInteger(it.perPack) || it.perPack < 2 || it.perPack > 10000)) fail('عدد القطع في العلبة من ٢ فأكتر');
    if (it.perPack == null && it.packBarcode) fail('حدد عدد القطع في العلبة الأول');
    if (it.warrantyMonths != null && !(Number.isInteger(it.warrantyMonths) && it.warrantyMonths >= 0 && it.warrantyMonths <= 120)) fail('مدة الضمان غير صالحة');
    if (it.madeInShop && (it.openQty > 0)) fail('الصنف المعمول في المحل ملوش مخزون');
    if (svc && it.openQty > 0) fail('الخدمة ملهاش مخزون');
    if (it.tierPrices != null) {
      const t = a.tiers || fail('النشاط ده مفيهوش شرائح أسعار');
      if (!Array.isArray(it.tierPrices) || it.tierPrices.length !== t.length) fail('لازم سعر لكل شريحة (' + t.join('، ') + ')');
      for (const p of it.tierPrices) if (!isNum(p) || p < 0 || p > LIM.money) fail('سعر شريحة غير صالح');
    }
    if (it.pricedSizes != null) {
      if (!Array.isArray(it.pricedSizes)) fail('الأحجام غير صالحة');
      const seen = new Set();
      for (const s of it.pricedSizes) { if (!s.label || !isNum(s.price) || s.price <= 0 || s.price > LIM.money) fail('كل حجم محتاج اسم وسعر'); if (seen.has(s.label)) fail('حجم مكرر: ' + s.label); seen.add(s.label); }
    }
    if (it.rollLength != null && !(Number.isInteger(it.rollLength) && it.rollLength >= 1 && it.rollLength <= 10000)) fail('طول اللفة غير صالح');
    if (act === 'electric' && it.unit === 'm' && !it.rollLength) fail('الصنف بالمتر لازم له طول لفة');
    if (act === 'gold') {
      if (!isNum(it.weight) || it.weight <= 0 || it.weight > LIM.gram || !dec(it.weight, 3)) fail('الوزن من ٣ خانات عشرية بالكتير');
      if (!['24', '21', '18'].includes(String(it.karat))) fail('العيار ٢٤ أو ٢١ أو ١٨');
      if (it.stonesWeight != null && !(isNum(it.stonesWeight) && it.stonesWeight >= 0 && it.stonesWeight < it.weight)) fail('وزن الأحجار لازم يكون أقل من الوزن');
      const mt = it.makingType || 'للجرام'; if (!['للجرام', 'مقطوعة', 'نسبة'].includes(mt)) fail('نوع المصنعية غير صالح');
      if (it.makingValue != null && !(isNum(it.makingValue) && it.makingValue >= 0 && it.makingValue <= LIM.money)) fail('قيمة المصنعية غير صالحة');
    }
    if (act === 'vape') {
      if (!it.vapeKind) fail('اختار نوع الصنف');
      if (it.vapeKind === 'سائل' && !(Number.isInteger(it.volumeMl) && it.volumeMl > 0)) fail('حجم السائل بالمل');
    }
    if (it.sizes && act !== 'clothes') fail('المقاسات للملابس بس');
    if (act === 'clothes' && it.cellQty) {
      const cells = new Set(); for (const s of it.sizes) for (const c of it.colors) cells.add(s + '|' + c);
      for (const [k, v] of Object.entries(it.cellQty)) { if (!cells.has(k)) fail('خانة غير موجودة: ' + k); if (!Number.isInteger(v) || v < 0 || v > LIM.qty) fail('كمية خانة غير صالحة'); }
    }
    if (it.seasonFrom || it.seasonTo || it.seasonPrice) {
      if (!(it.seasonFrom && it.seasonTo && it.seasonPrice > 0)) fail('السعر الموسمي محتاج بداية ونهاية وسعر');
      if (it.seasonFrom > it.seasonTo) fail('بداية الموسم بعد نهايته');
    }
    if (it.trackExpiry && it.openQty > 0 && !it.openExpiry) fail('اكتب تاريخ انتهاء الكمية الافتتاحية');
    for (const bc of [it.barcode, it.packBarcode]) if (bc) {
      if (!/^[0-9A-Za-z\-]{3,40}$/.test(bc)) fail('الباركود حروف وأرقام من ٣ لـ٤٠');
      const dup = db.items.find(x => x.id !== (opt && opt.selfId) && (x.barcode === bc || x.packBarcode === bc));
      if (dup) fail('الباركود موجود في «' + dup.name + '»');
    }
    return it;
  };
  O.addItem = (db, user, raw) => {
    need(user, 'stock.edit', 'إضافة الأصناف للمدير بس');
    const it = O.checkItem(db, raw); const act = db.shop.activity;
    it.id = ++db.seq.item; it.type = act; it.createdTs = now(db);
    const open = it.openQty; delete it.openQty; const cells = it.cellQty; delete it.cellQty;
    db.items.push(it);
    if (cells) { for (const [cell, q] of Object.entries(cells)) { if (q > 0) O.receive(db, user, it.id, q, { cell, kind: 'open' }); } }
    else if (open > 0) O.receive(db, user, it.id, open, { exp: it.openExpiry, kind: 'open' });
    if (act === 'gold') pushMove(db, it.id, 1, 'open', {});
    return it;
  };
  const byId = (db, id) => db.items.find(i => i.id === id) || fail('صنف غير موجود');

  /* ---------- المخزون: كل حاجة حركات ---------- */
  const pushMove = (db, itemId, qty, kind, x) => { db.moves.push(Object.assign({ id: ++db.seq.move, ts: now(db), itemId, qty, kind }, x || {})); };
  O.stockOf = (db, itemId, f) => {
    const it = byId(db, itemId); if (it.isService || it.madeInShop) return Infinity;
    let s = 0; f = f || {};
    for (const m of db.moves) { if (m.itemId !== itemId) continue; if (f.cell && m.cell !== f.cell) continue; if (f.batch && m.batch !== f.batch) continue; if (f.roll && m.roll !== f.roll) continue; s += m.qty; }
    return round3(s);
  };
  O.receive = (db, user, itemId, qty, o) => {
    o = o || {}; if (o.kind !== 'open') need(user, 'receive', 'الاستلام لصاحب الصلاحية');
    const it = byId(db, itemId);
    if (it.isService || it.madeInShop) fail('الصنف ده ملوش مخزون');
    if (!isNum(qty) || qty <= 0 || qty > LIM.qty) fail('الكمية غير صالحة');
    if (it.unit === 'piece' && !Number.isInteger(qty)) fail('القطع كمية صحيحة');
    if (it.unit !== 'piece' && !dec(qty, 3)) fail('الكمية بحد أقصى ٣ خانات عشرية');
    const kind = o.kind || 'receive';
    if (it.sizes) { if (!o.cell || !it.sizes.some(s => it.colors.some(c => s + '|' + c === o.cell))) fail('اختار المقاس واللون'); pushMove(db, itemId, qty, kind, { cell: o.cell }); return; }
    if (it.rollLength && it.unit === 'm') {
      if (!Number.isInteger(qty)) fail('عدد اللفات صحيح');
      for (let i = 0; i < qty; i++) { const rid = ++db.seq.roll; db.rolls.push({ id: rid, itemId, length: it.rollLength }); pushMove(db, itemId, it.rollLength, kind, { roll: rid }); }
      return;
    }
    if (it.trackExpiry) {
      if (!o.exp || !/^\d{4}-\d{2}-\d{2}$/.test(o.exp)) fail('اكتب تاريخ الانتهاء');
      if (o.exp <= today(db)) fail('التاريخ منتهي أو النهارده: مينفعش تستلم بضاعة منتهية');
      const bid = ++db.seq.batch; db.batches[bid] = { itemId, exp: o.exp }; pushMove(db, itemId, qty, kind, { batch: bid }); return;
    }
    if (it.trackSerial) {
      const ser = o.serials || fail('اكتب سيريال كل قطعة');
      if (ser.length !== qty) fail('عدد السيريالات لازم يساوي الكمية');
      for (const s of ser) { checkSerial(db, it, s); if (db.serials[s]) fail('السيريال موجود قبل كده: ' + s); }
      for (const s of ser) db.serials[s] = { itemId, status: 'in' };
    }
    pushMove(db, itemId, qty, kind, {});
  };
  const checkSerial = (db, it, s) => {
    if (typeof s !== 'string') fail('سيريال غير صالح');
    if (db.shop.activity === 'mobile' ? !/^\d{15}$/.test(s) : !/^[0-9A-Za-z\-]{6,30}$/.test(s)) fail(db.shop.activity === 'mobile' ? 'IMEI لازم يكون ١٥ رقم' : 'السيريال ٦ حروف أو أرقام على الأقل');
  };
  O.rollsOf = (db, itemId) => db.rolls.filter(r => r.itemId === itemId).map(r => ({ id: r.id, length: r.length, remaining: round3(O.stockOf(db, itemId, { roll: r.id })) }));
  const GRAM = { 24: 1, 21: 0.875, 18: 0.75 };
  O.gramPrice = (db, karat) => round2(db.shop.settings.goldG24 * GRAM[karat]);
  O.goldPrice = (db, it) => {
    const net = round3(it.weight - (it.stonesWeight || 0)); const val = net * O.gramPrice(db, it.karat);
    const mt = it.makingType || 'للجرام', mv = it.makingValue || 0;
    const making = mt === 'للجرام' ? it.weight * mv : mt === 'مقطوعة' ? mv : val * mv / 100;
    return round2(val + making);
  };

  /* ---------- التسعير ---------- */
  O.priceFor = (db, it, ctx) => {
    ctx = ctx || {};
    if (db.shop.activity === 'gold') return O.goldPrice(db, it);
    let p = it.salePrice;
    if (it.seasonPrice && it.seasonFrom <= today(db) && today(db) <= it.seasonTo) p = it.seasonPrice;
    if (it.tierPrices && ctx.tier != null) { const t = it.tierPrices[ctx.tier]; if (t == null) fail('شريحة غير معروفة'); if (t > 0) p = t; }
    if (ctx.project && it.projectPrice > 0) p = it.projectPrice;
    if (it.pricedSizes && it.pricedSizes.length) { const s = it.pricedSizes.find(x => x.label === ctx.size); if (!s) fail('اختار الحجم'); p = s.price; }
    if (ctx.pack) { if (!it.perPack) fail('الصنف ملوش علبة'); p = round2(p * it.perPack); }
    return round2(p);
  };

  /* المجموع الفرعي ← خدمة ← ضريبة ← الإجمالي: دالة واحدة بتستخدمها الفاتورة والواجهة */
  O.totals = (db, sub, o) => {
    o = o || {}; const a = ACTIVITIES[db.shop.activity], st = db.shop.settings;
    const svcOn = a.features.includes('service') && st.serviceOn && !o.noService;
    const service = svcOn ? round2(sub * st.servicePct / 100) : 0;
    let tax = 0, total;
    if (st.taxOn && !a.noTax) {
      if (st.taxInclusive) { total = round2(sub + service); tax = round2(total - total / (1 + st.taxPct / 100)); }
      else { tax = round2((sub + service) * st.taxPct / 100); total = round2(sub + service + tax); }
    } else total = round2(sub + service);
    return { service, tax, total };
  };

  /* ---------- الفاتورة ---------- */
  O.openShiftOf = (db, user) => db.shifts.find(s => s.userId === user.id && !s.closeTs);
  const drawerRow = (db, shift, kind, amount, ref) => db.drawer.push({ ts: now(db), shiftId: shift.id, kind, amount: round2(amount), ref });
  O.balanceOf = (db, cid) => round2(db.ledger.filter(l => l.customerId === cid).reduce((s, l) => s + l.amount, 0));
  O.addCustomer = (db, user, c) => {
    need(user, 'collect', 'العملاء لصاحب الصلاحية');
    if (!c.name || !c.name.trim()) fail('اكتب اسم العميل');
    if (c.creditLimit != null && !(isNum(c.creditLimit) && c.creditLimit >= 0 && c.creditLimit <= LIM.money)) fail('حد الائتمان غير صالح');
    const o = { id: ++db.seq.cust, name: c.name.trim(), phone: c.phone || '', creditLimit: c.creditLimit || 0, tier: c.tier || 0 }; db.customers.push(o); return o;
  };
  const allocate = (db, it, qty, ctx) => {
    const todayS = today(db);
    if (it.isService || it.madeInShop) return [{ qty }];
    if (it.sizes) {
      if (!ctx.cell) fail('اختار المقاس واللون'); const av = O.stockOf(db, it.id, { cell: ctx.cell });
      if (av < qty) fail('المتاح من «' + it.name + '» (' + ctx.cell.replace('|', ' / ') + ') ' + av); return [{ qty, cell: ctx.cell }];
    }
    if (it.rollLength && it.unit === 'm') {
      if (qty < 1) fail('أقل قص متر واحد');
      const fits = O.rollsOf(db, it.id).filter(r => r.remaining >= qty).sort((x, y) => x.remaining - y.remaining);
      if (!fits.length) fail('مفيش لفة فيها ' + qty + ' متر متصلين'); return [{ qty, roll: fits[0].id }];
    }
    if (it.trackExpiry) {
      const bs = Object.entries(db.batches).filter(([, b]) => b.itemId === it.id).map(([id, b]) => ({ id: +id, exp: b.exp, rem: O.stockOf(db, it.id, { batch: +id }) }))
        .filter(b => b.rem > 0).sort((x, y) => x.exp.localeCompare(y.exp));
      const live = bs.filter(b => b.exp >= todayS), dead = bs.filter(b => b.exp < todayS);
      const have = round3(live.reduce((s, b) => s + b.rem, 0));
      if (have < qty) fail(dead.length && have === 0 ? 'الصنف «' + it.name + '» منتهي الصلاحية: ممنوع البيع' : 'المتاح غير المنتهي من «' + it.name + '» ' + have);
      let left = qty; const out = [];
      for (const b of live) { if (left <= 0) break; const t = Math.min(left, b.rem); out.push({ qty: t, batch: b.id }); left = round3(left - t); }
      return out;
    }
    const av = O.stockOf(db, it.id); if (av < qty) fail('المتاح من «' + it.name + '» ' + av); return [{ qty }];
  };
  /* الشيكات (اختيارية: ذهب وجملة وكاميرات، وبتتفعّل من الإعدادات) */
  const checkCheque = (db, c) => {
    if (!c) fail('بيانات الشيك ناقصة');
    if (!/^\d{3,20}$/.test(String(c.no || ''))) fail('رقم الشيك أرقام من ٣ لـ٢٠');
    if (!c.bank || !String(c.bank).trim()) fail('اسم البنك إجباري');
    if (!c.drawer || !String(c.drawer).trim()) fail('اسم محرّر الشيك إجباري');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(c.dueDate || '')) fail('تاريخ استحقاق الشيك غير صالح');
    if (c.dueDate < today(db)) fail('تاريخ الشيك فات: مينفعش تستلمه');
    const yr = O.localDate(now(db) + 366 * 86400000, db.tz); if (c.dueDate > yr) fail('تاريخ الشيك بعيد (أكتر من سنة)');
    if (db.cheques.some(x => x.no === String(c.no) && x.bank === String(c.bank).trim() && x.status !== 'ملغي')) fail('الشيك ده مسجّل قبل كده');
    return { no: String(c.no), bank: String(c.bank).trim(), drawer: String(c.drawer).trim(), dueDate: c.dueDate };
  };
  O.makeInvoice = (db, user, req) => {
    need(user, 'sell', 'البيع مش من صلاحياتك');
    const act = db.shop.activity, a = ACTIVITIES[act], o = req.opts || {};
    const shift = O.openShiftOf(db, user) || fail('افتح وردية الأول');
    if (!req.lines || !req.lines.length) fail('الفاتورة فاضية');
    if (a.features.includes('ageGate') && !o.ageConfirmed) fail('لازم تأكيد السن ١٨ سنة قبل الدفع');
    const cust = req.customerId ? db.customers.find(c => c.id === req.customerId) || fail('عميل غير موجود') : null;
    const lines = [], commit = [], serialsUsed = new Set(); let sub = 0;
    for (const L of req.lines) {
      if (L.system) {
        if (!['session', 'preorder'].includes(L.system) || !isNum(L.fixedPrice) || L.fixedPrice <= 0 || L.fixedPrice > LIM.money) fail('بند نظام غير صالح');
        const lt0 = round2(L.fixedPrice); sub = round2(sub + lt0);
        lines.push({ itemId: null, name: L.name, qty: 1, unit: 'خدمة', price: lt0, total: lt0, serials: null, alloc: [{ qty: 1 }], stockQty: 0, ctx: {}, mods: '', returned: 0, kind: 'service', system: L.system });
        continue;
      }
      const it = byId(db, L.itemId), ctx = Object.assign({}, L.ctx || {}); const qty = L.qty;
      if (!isNum(qty) || qty <= 0 || qty > LIM.qty) fail('كمية غير صالحة');
      if (it.unit === 'piece' && !Number.isInteger(qty)) fail('«' + it.name + '» بالقطعة: كمية صحيحة');
      if (it.unit !== 'piece' && !dec(qty, 3)) fail('الكمية بحد أقصى ٣ خانات عشرية');
      if (ctx.pack && !Number.isInteger(qty)) fail('العلب كمية صحيحة');
      if (ctx.tier == null && req.tier != null && it.tierPrices) ctx.tier = req.tier;
      const stockQty = ctx.pack ? qty * it.perPack : qty;
      const price = O.priceFor(db, it, ctx);
      if (act !== 'gold' && !(price > 0)) fail('سعر «' + it.name + '» غير مظبوط');
      let serials = null;
      if (it.trackSerial) {
        serials = L.serials || []; if (serials.length !== stockQty) fail('اكتب سيريال كل قطعة من «' + it.name + '»');
        for (const s of serials) { checkSerial(db, it, s); if (serialsUsed.has(s)) fail('سيريال مكرر: ' + s); serialsUsed.add(s);
          const r = db.serials[s]; if (!r || r.itemId !== it.id || r.status !== 'in') fail('السيريال ' + s + ' مش متاح للبيع'); }
      }
      const alloc = allocate(db, it, stockQty, ctx);
      const lt = round2(qty * price); sub = round2(sub + lt);
      lines.push({ itemId: it.id, name: it.name + (ctx.size ? ' — ' + ctx.size : '') + (ctx.cell ? ' (' + ctx.cell.replace('|', ' / ') + ')' : ''), qty, unit: ctx.pack ? 'علبة' : it.unit,
        price, total: lt, serials, alloc, stockQty, ctx, mods: L.mods || '', returned: 0, kind: it.isService ? 'service' : 'goods' });
      commit.push({ it, alloc, serials });
    }
    const { service, tax, total } = O.totals(db, sub, o);
    const okMethods = O.availableMethods(db);
    const pay = (req.payments || []).map(p => {
      if (p.method === 'شيك' && !okMethods.includes('شيك')) fail(O.chequesAllowed(db) ? 'الدفع بالشيك مقفول: فعّله من الإعدادات' : 'الشيكات مش متاحة في نشاط ' + a.noun);
      if (!okMethods.includes(p.method)) fail('طريقة دفع غير معروفة');
      if (!isNum(p.amount) || p.amount < 0 || p.amount > LIM.money) fail('مبلغ دفع غير صالح');
      const out = { method: p.method, amount: round2(p.amount) };
      if (p.method === 'شيك') out.cheque = checkCheque(db, p.cheque);
      return out;
    });
    if (pay.filter(p => p.method === 'شيك').length > 1) fail('شيك واحد بس في الفاتورة');
    const chqAmt = round2(pay.filter(p => p.method === 'شيك').reduce((x, p) => x + p.amount, 0));
    const paid = round2(pay.reduce((s, p) => s + p.amount, 0)); const cash = round2(pay.filter(p => p.method === 'كاش').reduce((s, p) => s + p.amount, 0));
    const dep = round2(o.depositApplied || 0); if (dep < 0 || dep > total + 0.004) fail('العربون أكبر من الفاتورة');
    if (paid + dep + 0.004 < total) fail('المدفوع أقل من المطلوب بـ ' + round2(total - dep - paid));
    const change = round2(paid + dep - total); if (change > cash + 0.004) fail('الباقي لازم يتردّ من الكاش');
    const credit = round2(pay.filter(p => p.method === 'آجل').reduce((s, p) => s + p.amount, 0));
    if (credit > 0 && !cust) fail('الآجل لازم عميل');
    if (cust && (credit > 0 || chqAmt > 0)) {
      if (cust.creditLimit > 0 && O.balanceOf(db, cust.id) + credit + chqAmt > cust.creditLimit + 0.004) { if (!(o.creditOverride && O.can(user, 'credit.override'))) fail('العميل عدّى حد الائتمان: محتاج موافقة مدير'); }
    }
    const inv = { no: ++db.seq.inv, ts: now(db), day: wday(db, now(db)), userId: user.id, shiftId: shift.id, customerId: cust ? cust.id : null, lines, sub, service, tax, total,
      payments: pay, change, depositApplied: dep, ageConfirmed: !!o.ageConfirmed, table: o.table || null, room: o.room || null, refunded: 0, returns: [], note: o.note || '' };
    db.invoices.push(inv);
    for (const c of commit) { for (const al of c.alloc) if (!c.it.isService && !c.it.madeInShop) pushMove(db, c.it.id, -al.qty, 'sale', { batch: al.batch, roll: al.roll, cell: al.cell, ref: inv.no });
      if (c.serials) for (const s of c.serials) db.serials[s] = { itemId: c.it.id, status: 'sold', invoiceNo: inv.no }; }
    if (cash - change !== 0) drawerRow(db, shift, 'sale_cash', cash - change, inv.no);
    if (credit > 0) db.ledger.push({ customerId: cust.id, kind: 'sale', amount: credit, ref: inv.no });
    const cp = pay.find(p => p.method === 'شيك');
    if (cp) {
      const c = Object.assign({ id: ++db.seq.chq, invoiceNo: inv.no, customerId: cust ? cust.id : null, amount: cp.amount, status: 'مستلم', ts: now(db), history: [{ ts: now(db), status: 'مستلم', by: user.id }] }, cp.cheque);
      db.cheques.push(c); if (cust) db.ledger.push({ customerId: cust.id, kind: 'cheque', amount: cp.amount, ref: c.id });
    }
    return inv;
  };

  /* ---------- المرتجع ---------- */
  O.refund = (db, user, invNo, picks, o) => {
    o = o || {}; need(user, 'return', 'المرتجع مش من صلاحياتك');
    const inv = db.invoices.find(i => i.no === invNo) || fail('فاتورة غير موجودة');
    if (!o.reason || !o.reason.trim()) fail('سبب المرتجع إجباري');
    const days = (now(db) - inv.ts) / 86400000;
    if (days > db.shop.settings.returnDays) { if (!(o.override && O.can(user, 'return.override'))) fail('عدّت مدة المرتجع (' + db.shop.settings.returnDays + ' يوم): محتاج موافقة مدير'); }
    const shift = O.openShiftOf(db, user) || fail('افتح وردية الأول');
    if (!picks || !picks.length) fail('اختار سطر للمرتجع');
    let rsub = 0; const rec = [];
    for (const p of picks) {
      const L = inv.lines[p.idx] || fail('سطر غير موجود');
      if (!isNum(p.qty) || p.qty <= 0 || p.qty + L.returned > L.qty + 1e-9) fail('كمية المرتجع أكبر من المباع');
      if (!Number.isInteger(p.qty) && L.unit !== 'kg' && L.unit !== 'l' && L.unit !== 'm') fail('كمية غير صالحة');
      rsub = round2(rsub + round2(p.qty * L.price)); rec.push({ L, qty: p.qty, serials: p.serials });
    }
    const fully = inv.lines.every((L, i) => round2(L.returned + (picks.filter(p => p.idx === i).reduce((s, p) => s + p.qty, 0))) >= L.qty - 1e-9);
    let amount;
    if (fully) amount = round2(inv.total - inv.refunded);
    else { const ratio = inv.sub ? rsub / inv.sub : 0; amount = round2(rsub + round2(inv.service * ratio) + round2(inv.tax * ratio)); }
    if (inv.refunded + amount > inv.total + 0.004) fail('إجمالي المرتجع أكبر من الفاتورة');
    const method = o.method || 'كاش';
    if (method === 'كاش' && db.cheques.some(c => c.invoiceNo === inv.no && c.status !== 'محصّل')) fail('الفاتورة فيها شيك لسه ماتحصّلش: رجّع بالرصيد أو بعد تحصيل الشيك');
    if (method === 'رصيد عميل' && !inv.customerId) fail('الفاتورة مش على عميل');
    for (const r of rec) {
      const L = r.L, frac = r.qty / L.qty; L.returned = round3(L.returned + r.qty);
      if (!o.damaged && L.kind === 'goods') {
        for (const al of L.alloc) { const q = round3(al.qty * frac); if (q > 0) pushMove(db, L.itemId, q, 'return', { batch: al.batch, roll: al.roll, cell: al.cell, ref: inv.no }); }
        if (L.serials && r.serials) for (const s of r.serials) { if (!L.serials.includes(s)) fail('سيريال مش من الفاتورة'); db.serials[s] = { itemId: L.itemId, status: 'in' }; }
      }
    }
    if (method === 'كاش') drawerRow(db, shift, 'refund_cash', -amount, inv.no);
    if (method === 'رصيد عميل') db.ledger.push({ customerId: inv.customerId, kind: 'refund', amount: -amount, ref: inv.no });
    inv.refunded = round2(inv.refunded + amount);
    inv.returns.push({ ts: now(db), userId: user.id, amount, method, reason: o.reason.trim(), damaged: !!o.damaged });
    return { amount, method };
  };

  /* ---------- الوردية والدرج (العدّ أعمى) ---------- */
  O.openShift = (db, user, count) => {
    if (O.openShiftOf(db, user)) fail('عندك وردية مفتوحة');
    if (!isNum(count) || count < 0 || count > LIM.money) fail('اكتب رصيد الدرج اللي عديته');
    const s = { id: ++db.seq.shift, userId: user.id, openTs: now(db), day: wday(db, now(db)), openCount: round2(count) }; db.shifts.push(s); drawerRow(db, s, 'open', count); return s;
  };
  O.expectedCash = (db, shiftId) => round2(db.drawer.filter(d => d.shiftId === shiftId).reduce((s, d) => s + d.amount, 0));
  O.closeShift = (db, user, counted, o) => {
    o = o || {}; const s = O.openShiftOf(db, user) || fail('مفيش وردية مفتوحة');
    if (!isNum(counted) || counted < 0 || counted > LIM.money) fail('اكتب المبلغ المعدود');
    const open = db.sessions.filter(x => x.shiftId === s.id && x.status === 'open'); if (open.length) fail('فيه جلسات مفتوحة: ' + open.map(x => 'روم ' + x.room).join('، '));
    const openChecks = Object.keys(db.checks).filter(t => db.checks[t].userId === user.id && db.checks[t].lines.length); if (openChecks.length) fail('فيه طاولات مفتوحة: ' + openChecks.join('، '));
    const exp = O.expectedCash(db, s.id), v = round2(counted - exp);
    if (Math.abs(v) >= 0.01 && !(o.reason && o.reason.trim())) fail('فيه فرق ' + v + ': اكتب السبب');
    if (Math.abs(v) > db.shop.settings.varianceCap && !(o.managerApproved && O.can(o.approver, 'reports'))) fail('الفرق فوق السقف: محتاج كود مدير');
    s.closeTs = now(db); s.closeCount = round2(counted); s.expected = exp; s.variance = v; s.reason = o.reason || '';
    return { expected: exp, counted: round2(counted), variance: v };
  };
  O.drawerOut = (db, user, amount, reason) => {
    const s = O.openShiftOf(db, user) || fail('افتح وردية الأول'); if (!reason) fail('اكتب السبب');
    if (!isNum(amount) || amount <= 0 || amount > LIM.money) fail('مبلغ غير صالح'); drawerRow(db, s, 'expense', -amount, reason);
  };
  O.collect = (db, user, cid, amount, method) => {
    need(user, 'collect', 'التحصيل لصاحب الصلاحية'); const s = O.openShiftOf(db, user) || fail('افتح وردية الأول');
    if (!isNum(amount) || amount <= 0) fail('مبلغ غير صالح'); const bal = O.balanceOf(db, cid); if (amount > bal + 0.004) fail('المبلغ أكبر من الرصيد');
    db.ledger.push({ customerId: cid, kind: 'collect', amount: -round2(amount), ref: method }); if ((method || 'كاش') === 'كاش') drawerRow(db, s, 'collect', amount, cid);
  };
  O.dayReport = (db, user, day) => {
    need(user, 'reports', 'التقارير للمدير'); const inv = db.invoices.filter(i => i.day === day); const by = {};
    for (const i of inv) for (const p of i.payments) by[p.method] = round2((by[p.method] || 0) + p.amount - (p.method === 'كاش' ? i.change : 0));
    const sales = round2(inv.reduce((s, i) => s + i.total, 0)), refunds = round2(inv.reduce((s, i) => s + i.returns.reduce((x, r) => x + r.amount, 0), 0));
    const dep = db.preorders.filter(p => p.status === 'open').reduce((s, p) => s + p.deposit, 0);
    const chq = db.cheques.filter(c => wday(db, c.ts) === day);
    return { day, invoices: inv.length, sales, refunds, net: round2(sales - refunds), byMethod: by, depositsLiability: round2(dep),
      chequesReceived: round2(chq.reduce((x, c) => x + c.amount, 0)), chequesOpen: db.cheques.filter(c => c.status === 'مستلم' || c.status === 'مودع').length,
      shifts: db.shifts.filter(s => s.day === day).map(s => ({ id: s.id, userId: s.userId, variance: s.variance })) };
  };

  /* ---------- دورة حياة الشيك ---------- */
  const chq = (db, user, id) => { need(user, 'cheque', 'الشيكات لصاحب الصلاحية'); return db.cheques.find(c => c.id === id) || fail('شيك غير موجود'); };
  const setChq = (db, user, c, st, extra) => { c.status = st; c.history.push(Object.assign({ ts: now(db), status: st, by: user.id }, extra || {})); return c; };
  O.chequeDeposit = (db, user, id) => { const c = chq(db, user, id); if (c.status !== 'مستلم') fail('الشيك مش «مستلم»: ' + c.status); if (today(db) < c.dueDate) fail('الشيك مستقبلي: مينفعش يتودع قبل ' + c.dueDate); return setChq(db, user, c, 'مودع'); };
  O.chequeCollect = (db, user, id) => { const c = chq(db, user, id); if (c.status !== 'مودع') fail('الشيك لازم يتودع الأول'); setChq(db, user, c, 'محصّل');
    if (c.customerId) db.ledger.push({ customerId: c.customerId, kind: 'cheque_collect', amount: -c.amount, ref: c.id }); return c; };
  O.chequeBounce = (db, user, id, reason) => { const c = chq(db, user, id); if (c.status !== 'مودع') fail('الشيك لازم يتودع الأول'); if (!reason || !String(reason).trim()) fail('سبب الارتداد إجباري'); return setChq(db, user, c, 'مرتد', { reason: String(reason).trim() }); };
  O.chequesDue = (db, user, upTo) => { need(user, 'cheque', 'الشيكات لصاحب الصلاحية'); return db.cheques.filter(c => (c.status === 'مستلم') && c.dueDate <= (upTo || today(db))); };

  O._internal = { pushMove, drawerRow, wday, today, now, need, fail, isNum, byId, allocate };
  root.ODY = O; if (typeof module !== 'undefined') module.exports = O;
})(typeof window !== 'undefined' ? window : globalThis);
