package app.homemeters.shared.calc

import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Payment
import app.homemeters.shared.model.PaymentAccount

/**
 * A standing order ("since" YYYY-MM + monthly) counts as paid on the 1st of every month up to now,
 * unless a manual payment already exists for that month. (Port of `allPayments`.)
 */
fun allPayments(p: PaymentAccount, nowK: Int): List<Payment> {
    val out = p.payments.toMutableList()
    if (p.since.isNotEmpty() && p.monthly != 0.0) {
        val (y, m) = p.since.split('-').map { it.toInt() }
        for (k in (y * 12 + m - 1)..nowK) {
            if (p.payments.any { Dates.ym(Dates.parseUtc(it.d)) == k }) continue
            out.add(Payment(d = Dates.ymToDate(k), eur = p.monthly, note = "автоматически", auto = true))
        }
    }
    return out
}

enum class Cat { rent, nk, power, water, oil }

/** JS SERIES order — also the stacking/averaging order. */
val SERIES = listOf(Cat.rent, Cat.nk, Cat.power, Cat.water, Cat.oil)

data class SummaryMonth(
    val key: Int,
    val label: String,
    val total: Double,
    val power: Double?,
    val water: Double?,
    val oil: Double?,
    val rent: Double?,
    val nk: Double?,
) {
    operator fun get(c: Cat): Double? = when (c) {
        Cat.power -> power
        Cat.water -> water
        Cat.oil -> oil
        Cat.rent -> rent
        Cat.nk -> nk
    }
}

data class SummaryCalc(
    val months: List<SummaryMonth>,
    val full: List<SummaryMonth>,
    val avg: Map<Cat, Double>,
    val avgTotal: Double,
    val span: Map<Cat, Int>,
)

// function summaryCalc(){
//   const m=new Map(), part={}, add=(k,cat,v,partial)=>{if(!v)return;if(!m.has(k))m.set(k,{key:k});const o=m.get(k);o[cat]=(o[cat]||0)+v;if(partial)(part[cat]=part[cat]||new Set()).add(k);};
//   for(const id of ['power','water']){const M=S.meters[id]; if(!M||M.nk) continue; meterCalc(M).months.forEach(o=>add(o.key,id,o.cost,o.partial));}
//   if(!S.oil.nk){const c=oilCalc(); if(c.ppl) c.months.forEach(o=>add(o.key,'oil',o.qty*c.ppl,o.partial));}
//   allPayments('rent').forEach(x=>add(ym(pd(x.d)),'rent',x.eur));
//   allPayments('nk').forEach(x=>add(ym(pd(x.d)),'nk',x.eur));
//   const keys=[...m.keys()]; if(!keys.length) return {months:[]};
//   const lo=Math.min(...keys), hi=Math.max(...keys,nowK()), months=[];
//   for(let k=lo;k<=hi;k++){const o=m.get(k)||{key:k}; o.total=SERIES.reduce((s,[c])=>s+(o[c]||0),0); o.label=ymLabel(k); months.push(o);}
//   while(months.length>2 && months[0].total < 0.15*Math.max(...months.map(o=>o.total))) months.shift();
//   const full=months.filter(o=>o.key<nowK() && o.total>0);
//   const avg={}, span={};
//   SERIES.forEach(([c])=>{
//     const ks=months.filter(o=>o[c]&&o.key<nowK()&&!(part[c]&&part[c].has(o.key))).map(o=>o.key);
//     if(!ks.length){avg[c]=0;return;}
//     const a=Math.min(...ks), b=Math.max(...ks), inR=months.filter(o=>o.key>=a&&o.key<=b&&!(part[c]&&part[c].has(o.key)));
//     avg[c]=inR.reduce((s,o)=>s+(o[c]||0),0)/inR.length; span[c]=inR.length;
//   });
//   avg.total=SERIES.reduce((s,[c])=>s+avg[c],0);
//   return {months, full, avg, span};
// }
/**
 * [on] says whether a module (power, water, heating, rent, nk) is switched on; items of switched-off
 * modules are left out of months, averages and totals. Their data is untouched.
 */
fun summaryCalc(s: HomeState, nowK: Int, on: (String) -> Boolean = { true }): SummaryCalc {
    val m = LinkedHashMap<Int, MutableMap<Cat, Double>>()
    val part = mutableMapOf<Cat, MutableSet<Int>>()

    fun add(k: Int, cat: Cat, v: Double?, partial: Boolean = false) {
        if (v == null || v == 0.0) return
        if (!on(if (cat == Cat.oil) "heating" else cat.name)) return
        val o = m.getOrPut(k) { mutableMapOf() }
        o[cat] = (o[cat] ?: 0.0) + v
        if (partial) part.getOrPut(cat) { mutableSetOf() }.add(k)
    }

    for (id in listOf(Cat.power, Cat.water)) {
        val meter = when (id) {
            Cat.power -> s.meters.power
            else -> s.meters.water
        }
        if (meter.nk) continue
        meterCalc(meter).months.forEach { o -> add(o.key, id, o.cost, o.partial) }
    }
    if (!s.oil.nk) {
        val c = oilCalc(s.oil)
        if (c.ppl != null) c.months.forEach { o -> add(o.key, Cat.oil, o.qty * c.ppl, o.partial) }
    }
    allPayments(s.rent, nowK).forEach { x -> add(Dates.ym(Dates.parseUtc(x.d)), Cat.rent, x.eur) }
    allPayments(s.nk, nowK).forEach { x -> add(Dates.ym(Dates.parseUtc(x.d)), Cat.nk, x.eur) }

    if (m.isEmpty()) return SummaryCalc(emptyList(), emptyList(), emptyMap(), 0.0, emptyMap())

    val lo = m.keys.min()
    val hi = maxOf(m.keys.max(), nowK)
    val months = (lo..hi).map { k ->
        val o = m[k]
        SummaryMonth(
            key = k,
            label = ymLabel(k),
            total = SERIES.sumOf { o?.get(it) ?: 0.0 },
            power = o?.get(Cat.power),
            water = o?.get(Cat.water),
            oil = o?.get(Cat.oil),
            rent = o?.get(Cat.rent),
            nk = o?.get(Cat.nk),
        )
    }
    val trimmed = months.toMutableList()
    while (trimmed.size > 2 && trimmed.first().total < 0.15 * trimmed.maxOf { it.total }) trimmed.removeAt(0)
    val full = trimmed.filter { it.key < nowK && it.total > 0 }

    val avg = mutableMapOf<Cat, Double>()
    val span = mutableMapOf<Cat, Int>()
    for (c in SERIES) {
        val ks = trimmed
            .filter { (it[c] ?: 0.0) != 0.0 && it.key < nowK && !(part[c]?.contains(it.key) ?: false) }
            .map { it.key }
        if (ks.isEmpty()) {
            avg[c] = 0.0
            continue
        }
        val a = ks.min()
        val b = ks.max()
        val inR = trimmed.filter { it.key in a..b && !(part[c]?.contains(it.key) ?: false) }
        avg[c] = inR.sumOf { it[c] ?: 0.0 } / inR.size
        span[c] = inR.size
    }
    val avgTotal = SERIES.sumOf { avg[it] ?: 0.0 }
    return SummaryCalc(trimmed, full, avg, avgTotal, span)
}

/** Extra helper used by screens (JS `c.used`). */
fun meterCalcUsedTotal(M: Meter): Double {
    val r = M.readings.sortedBy { Dates.parseUtc(it.date) }
    return if (r.size < 2) 0.0 else r.last().value - r.first().value
}
