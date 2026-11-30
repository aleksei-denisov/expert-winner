package app.homemeters.shared.calc

import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Reading
import kotlin.math.max

/**
 * Direct port of the web app's calculation core (public/index.html):
 * `toMonths`, `meterCalc`, `oilCalc`, `allPayments`, `summaryCalc`.
 * The JS source of truth is kept in comments above each ported block.
 */

data class Seg(val t0: Long, val t1: Long, val rate: Double)

/** One month bucket; `cost`/`norm` only set for meters (JS spreads meterCalc extras). */
data class MonthBucket(
    val key: Int,
    val label: String,
    val qty: Double,
    val days: Int,
    val fc: Boolean,
    val fcQty: Double?,
    val dim: Int,
    val partial: Boolean,
    val cost: Double? = null,
    val norm: Double? = null,
)

class MonthAcc(val key: Int) {
    var qty: Double = 0.0
    var days: Int = 0
    var fc: Boolean = false
    var fcQty: Double? = null
}

// function toMonths(segs, forecastRate){
//   const m = new Map(); if (!segs.length) return [];
//   const start = segs[0].t0, end = segs[segs.length-1].t1;
//   let i = 0;
//   for (let t=start; t<end; t+=DAY){
//     while (t>=segs[i].t1) i++;
//     const k=ym(t); if(!m.has(k)) m.set(k,{key:k,qty:0,days:0,fc:false});
//     const o=m.get(k); o.qty+=segs[i].rate; o.days++;
//   }
//   const lk = ym(end-DAY);
//   if (forecastRate!=null && m.has(lk)){ const o=m.get(lk); if (o.days<dim(lk)){ o.fcQty=o.qty+forecastRate*(dim(lk)-o.days); o.fc=true; } }
//   return [...m.values()].map(o=>({...o,label:ymLabel(o.key),dim:dim(o.key),partial:o.days<dim(o.key)}));
// }
fun toMonths(segs: List<Seg>, forecastRate: Double?): List<MonthBucket> {
    if (segs.isEmpty()) return emptyList()
    val m = LinkedHashMap<Int, MonthAcc>()
    val start = segs.first().t0
    val end = segs.last().t1
    var i = 0
    var t = start
    while (t < end) {
        while (t >= segs[i].t1) i++
        val k = Dates.ym(t)
        val o = m.getOrPut(k) { MonthAcc(k) }
        o.qty += segs[i].rate
        o.days++
        t += Dates.DAY_MS
    }
    val lk = Dates.ym(end - Dates.DAY_MS)
    if (forecastRate != null && m.containsKey(lk)) {
        val o = m.getValue(lk)
        if (o.days < Dates.dim(lk)) {
            o.fcQty = o.qty + forecastRate * (Dates.dim(lk) - o.days)
            o.fc = true
        }
    }
    return m.values.map { o ->
        MonthBucket(
            key = o.key, label = ymLabel(o.key), qty = o.qty, days = o.days, fc = o.fc,
            fcQty = o.fcQty, dim = Dates.dim(o.key), partial = o.days < Dates.dim(o.key),
        )
    }
}

data class MeterCalc(
    val r: List<Reading>,
    val ppu: Double,
    val months: List<MonthBucket>,
    val days: Double? = null,
    val used: Double? = null,
    val daily: Double? = null,
    val year: Double? = null,
    val lastRate: Double? = null,
    val costTotal: Double? = null,
    val yearCost: Double? = null,
    val paid: Double? = null,
)

// function meterCalc(M){
//   const r=[...M.readings].sort((a,b)=>pd(a[0])-pd(b[0]));
//   const ppu = M.priceUnit==='ct'? M.price/100 : M.price;
//   const out={r,ppu,months:[]};
//   if (r.length<2) return out;
//   const segs=[]; for(let i=1;i<r.length;i++){ const t0=pd(r[i-1][0]),t1=pd(r[i][0]); if(t1>t0) segs.push({t0,t1,rate:(r[i][1]-r[i-1][1])/((t1-t0)/DAY)}); }
//   if(!segs.length) return out;
//   const t0=segs[0].t0,t1=segs[segs.length-1].t1;
//   out.days=(t1-t0)/DAY; out.used=r[r.length-1][1]-r[0][1]; out.daily=out.used/out.days; out.year=out.daily*365;
//   out.lastRate=segs[segs.length-1].rate;
//   out.months=toMonths(segs,out.lastRate).map(o=>({...o,cost:o.qty*ppu+M.base/12*o.days/o.dim,norm:M.norm/365*o.days}));
//   out.costTotal=out.used*ppu+M.base*out.days/365;
//   out.yearCost=out.year*ppu+M.base;
//   out.paid=M.abs*out.days/30.4375;
//   return out;
// }
fun meterCalc(M: Meter): MeterCalc {
    val r = M.readings.sortedBy { Dates.parseUtc(it.date) }
    val ppu = if (M.priceUnit == "ct") M.price / 100 else M.price
    if (r.size < 2) return MeterCalc(r, ppu, emptyList())
    val segs = mutableListOf<Seg>()
    for (i in 1 until r.size) {
        val t0 = Dates.parseUtc(r[i - 1].date)
        val t1 = Dates.parseUtc(r[i].date)
        if (t1 > t0) segs.add(Seg(t0, t1, (r[i].value - r[i - 1].value) / ((t1 - t0).toDouble() / Dates.DAY_MS)))
    }
    if (segs.isEmpty()) return MeterCalc(r, ppu, emptyList())
    val t0 = segs.first().t0
    val t1 = segs.last().t1
    val days = (t1 - t0).toDouble() / Dates.DAY_MS
    val used = r.last().value - r.first().value
    val daily = used / days
    val year = daily * 365
    val lastRate = segs.last().rate
    val months = toMonths(segs, lastRate).map { o ->
        o.copy(cost = o.qty * ppu + M.base / 12 * o.days / o.dim, norm = M.norm / 365 * o.days)
    }
    val costTotal = used * ppu + M.base * days / 365
    val yearCost = year * ppu + M.base
    val paid = M.abs * days / 30.4375
    return MeterCalc(r, ppu, months, days, used, daily, year, lastRate, costTotal, yearCost, paid)
}
