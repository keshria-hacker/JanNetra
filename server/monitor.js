// Keep checks independent of user traffic and log only changes in availability.
export function monitor(db, photos, interval = 60000) {
  let current;
  let running;
  async function probe() {
    const [database, storage] = await Promise.allSettled([
      db.get('SELECT 1 FROM reports LIMIT 1'), photos.check(),
    ]);
    const next = {
      database: database.status === 'fulfilled',
      storage: storage.status === 'fulfilled',
      checkedAt: Date.now(),
    };
    next.ok = next.database && next.storage;
    if (next.ok !== current?.ok) console.info('Service health', next);
    current = next;
    return next;
  }
  function check() {
    // Render and public requests can arrive together. Cache successful checks briefly.
    if (current?.ok && Date.now() - current.checkedAt < 10000) return Promise.resolve(current);
    if (!running) running = probe().finally(() => { running = undefined; });
    return running;
  }
  const timer = setInterval(check, interval);
  timer.unref();
  return {
    check,
    async close() {
      clearInterval(timer);
      await running;
    },
  };
}
