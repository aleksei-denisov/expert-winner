package app.homemeters.shared.calc

import app.homemeters.shared.model.Oil
import app.homemeters.shared.model.OilEntry
import kotlin.math.max

data class OilCalc(
    val entries: List<OilEntryRef>,
    val ppl: Double? = null,
    val nowL: Double? = null,
    val nowD: String? = null,
    val used: Double? = null,
    val days: Double? = null,
    val daily: Double? = null,
    val recent: Double? = null,
    val daysLeft: Double? = null,
    val months: List<MonthBucket> = emptyList(),
)

/** Entry paired with its index in the ORIGINAL O.entries order (JS deletes by that index). */
data class OilEntryRef(val origIndex: Int, val entry: OilEntry)

// function oilCalc(){
//   const O=S.oil, toL=cm=>O.heightCm?cm/O.heightCm*O.tankL:0;
//   const e=[...O.entries].sort((a,b)=>pd(a.d)-pd(b.d)||(a.cm!=null)-(b.cm!=null));
//   const lv=e.filter(x=>x.cm!=null), fills=e.filter(x=>x.l);
//   const out={e,lv,fills,toL,months:[]};
//   const lastFill=fills[fills.length-1]; out.ppl=lastFill&&lastFill.eur?lastFill.eur/lastFill.l:null;
//   if(lv.length) { out.nowL=toL(lv[lv.length-1].cm); out.nowD=lv[lv.length-1].d; }
//   if(lv.length<2) return out;
//   const segs=[];
//   for(let i=1;i<lv.length;i++){
//     const t0=pd(lv[i-1].d),t1=pd(lv[i].d); if(t1<=t0) continue;
//     const added=fills.filter(f=>pd(f.d)>=t0&&pd(f.d)<=t1&&!(pd(f.d)===t0&&e.indexOf(f)<e.indexOf(lv[i-1]))).reduce((s,f)=>s+f.l,0);
//     const used=Math.max(0,toL(lv[i-1].cm)+added-toL(lv[i].cm));
//     segs.push({t0,t1,rate:used/((t1-t0)/DAY),used});
//   }
//   if(!segs.length) return out;
//   out.used=segs.reduce((s,x)=>s+x.used,0); out.days=(segs[segs.length-1].t1-segs[0].t0)/DAY; out.daily=out.used/out.days;
//   let u=0,dd=0; for(let i=segs.length-1;i>=0;i--){const s=segs[i];u+=s.used;dd+=(s.t1-s.t0)/DAY;if(dd>=60)break;}
//   out.recent=u/dd; out.daysLeft=out.recent>0?out.nowL/out.recent:null;
//   out.months=toMonths(segs,out.recent);
//   return out;
// }
fun oilCalc(O: Oil): OilCalc {
    val toL: (Double) -> Double = { cm -> if (O.heightCm != 0.0) cm / O.heightCm * O.tankL else 0.0 }

    val e: List<OilEntryRef> = O.entries
        .withIndex()
        .sortedWith(compareBy({ Dates.parseUtc(it.value.d) }, { if (it.value.cm != null) 1 else 0 }))
        .map { OilEntryRef(it.index, it.value) }
    val posOf = e.withIndex().associate { (pos, ref) -> ref.origIndex to pos }

    val lv = e.filter { it.entry.cm != null }
    val fills = e.filter { it.entry.l != null && it.entry.l != 0.0 }

    var ppl: Double? = null
    val lastFill = fills.lastOrNull()
    if (lastFill != null && (lastFill.entry.eur ?: 0.0) != 0.0) ppl = lastFill.entry.eur!! / lastFill.entry.l!!

    var nowL: Double? = null
    var nowD: String? = null
    if (lv.isNotEmpty()) {
        nowL = toL(lv.last().entry.cm!!)
        nowD = lv.last().entry.d
    }
    if (lv.size < 2) return OilCalc(e, ppl, nowL, nowD)

    data class OilSeg(val t0: Long, val t1: Long, val rate: Double, val used: Double)

    val segs = mutableListOf<OilSeg>()
    for (i in 1 until lv.size) {
        val prev = lv[i - 1]
        val cur = lv[i]
        val t0 = Dates.parseUtc(prev.entry.d)
        val t1 = Dates.parseUtc(cur.entry.d)
        if (t1 <= t0) continue
        val prevPos = posOf.getValue(prev.origIndex)
        val added = fills
            .filter { f ->
                val fd = Dates.parseUtc(f.entry.d)
                fd >= t0 && fd <= t1 && !(fd == t0 && posOf.getValue(f.origIndex) < prevPos)
            }
            .sumOf { it.entry.l!! }
        val used = max(0.0, toL(prev.entry.cm!!) + added - toL(cur.entry.cm!!))
        val spanDays = (t1 - t0).toDouble() / Dates.DAY_MS
        segs.add(OilSeg(t0, t1, used / spanDays, used))
    }
    if (segs.isEmpty()) return OilCalc(e, ppl, nowL, nowD)

    val usedTotal = segs.sumOf { it.used }
    val days = (segs.last().t1 - segs.first().t0).toDouble() / Dates.DAY_MS
    val daily = usedTotal / days
    var u = 0.0
    var dd = 0.0
    for (i in segs.indices.reversed()) {
        val s = segs[i]
        u += s.used
        dd += (s.t1 - s.t0).toDouble() / Dates.DAY_MS
        if (dd >= 60) break
    }
    val recent = u / dd
    val daysLeft = if (recent > 0) nowL?.let { it / recent } else null
    val months = toMonths(segs.map { Seg(it.t0, it.t1, it.rate) }, recent)
    return OilCalc(e, ppl, nowL, nowD, usedTotal, days, daily, recent, daysLeft, months)
}
