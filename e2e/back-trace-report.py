"""Reads Perfetto traces of opening an album and going back (e2e/startup-probe.sh, BACK_TRACES):
every frame of the app's main thread that took more than 40 ms, when it came (ms from the trace's
start) and the longest pieces inside it (Android's and Compose's own trace names; no data)."""
import sys, glob
from perfetto.trace_processor import TraceProcessor

PKG = "com.rubengb.sonora.debug"

def report(path):
    print(f"== {path.split('/')[-1]}")
    tp = TraceProcessor(trace=path)
    procs = list(tp.query(f"select upid, pid from process where name like '{PKG}%'"))
    if not procs:
        print("  (no app process)"); return
    pid = procs[0].pid
    main = [r.utid for r in tp.query(f"select utid from thread where tid = {pid}")]
    rt = [r.utid for r in tp.query(f"select utid from thread where upid = {procs[0].upid} and name = 'RenderThread'")]
    start = list(tp.query("select min(ts) as t from slice"))[0].t
    frames = tp.query(f"""
        select s.id, s.ts, s.dur, s.name from slice s join thread_track t on s.track_id = t.id
        where t.utid = {main[0]} and s.name like 'Choreographer#doFrame%' and s.dur > 40000000 order by s.ts""")
    for f in frames:
        print(f"  FRAME {f.dur / 1e6:6.0f} ms at {(f.ts - start) / 1e6:6.0f}")
        inner = tp.query(f"""
            select s.name, s.depth, s.dur from slice s join thread_track t on s.track_id = t.id
            where t.utid = {main[0]} and s.ts >= {f.ts} and s.ts < {f.ts + f.dur} and s.dur > 8000000 and s.depth between 1 and 14
            order by s.dur desc limit 18""")
        for r in inner:
            print(f"      d{r.depth:<2} {r.dur / 1e6:6.1f} ms  {r.name[:100]}")
        if rt:
            slow = tp.query(f"""
                select s.name, s.dur from slice s join thread_track t on s.track_id = t.id
                where t.utid = {rt[0]} and s.ts >= {f.ts} and s.ts < {f.ts + f.dur + 50000000} and s.dur > 15000000
                and (s.name like '%shader%' or s.name like '%upload%' or s.name like 'DrawFrame%') order by s.dur desc limit 4""")
            for r in slow:
                print(f"      RT  {r.dur / 1e6:6.1f} ms  {r.name[:80]}")

for f in sorted(glob.glob(sys.argv[1] + "/back-*.pftrace")):
    try:
        report(f)
    except Exception as e:
        print(f"== {f}: could not read ({type(e).__name__})")
