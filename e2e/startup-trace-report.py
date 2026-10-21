"""Reads Perfetto traces of Kalena's cold start (e2e/startup-probe.sh) and prints, for each gap of
more than 150 ms between two frames of the opening animation, what the app's main thread and its
RenderThread were doing: the longest slices (names of Android's and Kalena's own trace sections,
no data) and how the main thread spent the time (running, sleeping, waiting). Numbers only."""
import sys, glob
from perfetto.trace_processor import TraceProcessor

PKG = "com.rubengb.sonora.debug"

def report(path):
    print(f"== {path.split('/')[-1]}")
    tp = TraceProcessor(trace=path)
    procs = list(tp.query(f"select upid, pid from process where name like '{PKG}%'"))
    if not procs:
        print("  (no app process)"); return
    upid, pid = procs[0].upid, procs[0].pid
    threads = {r.utid: r.name for r in tp.query(f"select utid, name from thread where upid = {upid}")}
    main = [u for u, n in threads.items() if n and (n == PKG[-15:] or n.startswith("rubengb"))] or \
        [r.utid for r in tp.query(f"select utid from thread where tid = {pid}")]
    rt = [u for u, n in threads.items() if n == "RenderThread"]
    marks = list(tp.query("select ts, name from slice where name like 'KalenaIntro z=%' order by ts"))
    if len(marks) < 2:
        print("  (no animation markers)"); return
    print(f"  frames={len(marks)} span={(marks[-1].ts - marks[0].ts) / 1e6:.0f} ms")
    for a, b in zip(marks, marks[1:]):
        gap = (b.ts - a.ts) / 1e6
        if gap < 150:
            continue
        print(f"  GAP {gap:.0f} ms after {a.name.split(' ')[1]} (at {(a.ts - marks[0].ts) / 1e6:.0f} ms)")
        for label, utids in (("main", main), ("RenderThread", rt)):
            if not utids:
                continue
            ids = ",".join(str(u) for u in utids)
            rows = tp.query(f"""
                select s.name, s.depth, s.dur, s.ts from slice s join thread_track t on s.track_id = t.id
                where t.utid in ({ids}) and s.ts < {b.ts} and s.ts + s.dur > {a.ts} and s.dur > 15000000 and s.depth <= 8
                order by s.ts, s.depth limit 40""")
            for r in rows:
                print(f"    {label:12s} d{r.depth} {r.dur / 1e6:7.1f} ms +{(r.ts - a.ts) / 1e6:6.0f}  {r.name[:90]}")
            states = tp.query(f"""
                select state, sum(min(ts + dur, {b.ts}) - max(ts, {a.ts})) as t from thread_state
                where utid in ({ids}) and ts < {b.ts} and ts + dur > {a.ts} group by state order by t desc""")
            print(f"    {label:12s} states: " + ", ".join(f"{s.state}={s.t / 1e6:.0f}" for s in states))
        gc = tp.query(f"""
            select s.name, s.dur from slice s join thread_track t on s.track_id = t.id
            where t.utid in (select utid from thread where upid = {upid}) and s.ts < {b.ts} and s.ts + s.dur > {a.ts}
            and (s.name like '%GC%' or s.name like '%JIT%' or s.name like '%ompil%') and s.dur > 5000000 limit 10""")
        for r in gc:
            print(f"    other        {r.dur / 1e6:7.1f} ms  {r.name[:90]}")

for f in sorted(glob.glob(sys.argv[1] + "/*.pftrace")):
    try:
        report(f)
    except Exception as e:
        print(f"== {f}: could not read ({type(e).__name__})")
