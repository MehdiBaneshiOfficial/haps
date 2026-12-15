// Durable Object, one per group chat: per-user message counters and strikes.
// Kept here (not in KV) because it is written on almost every message.
export class Guard {
  constructor(state) { this.st = state.storage; }
  async fetch(req) {
    const b = await req.json();
    const res = (o) => new Response(JSON.stringify(o), { headers: { 'content-type': 'application/json' } });

    if (b.op === 'msg') {
      let m = (await this.st.get('m:' + b.uid)) || { w: 0, c: 0 };
      if (b.now - m.w > 60000) m = { w: b.now, c: 0 };
      m.c++;
      let d = (await this.st.get('d:' + b.uid)) || { day: b.day, c: 0, n: 0 };
      if (d.day !== b.day) d = { day: b.day, c: 0, n: 0 };
      d.c++;
      const over = d.c > b.perDay;
      const notify = over && !d.n;
      if (notify) d.n = 1;
      await this.st.put({ ['m:' + b.uid]: m, ['d:' + b.uid]: d });
      return res({ flood: m.c > b.perMin, over, notify, count: d.c });
    }
    if (b.op === 'strike') {
      let s = (await this.st.get('s:' + b.uid)) || { c: 0, t: 0 };
      if (b.now - s.t > 86400000) s = { c: 0, t: b.now };
      s.c++;
      const mute = s.c >= b.limit;
      await this.st.put('s:' + b.uid, mute ? { c: 0, t: b.now } : s);
      return res({ strikes: s.c, mute });
    }
    return res({ error: 'bad_op' });
  }
}
