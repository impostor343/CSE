// Offline local two-way synchronization coordinator (Bytewise <-> Luma v2).
// - Outbound (Bytewise -> Luma): session completions, reopens, date-wise planned lectures, and v2 reviews/notes.
// - Inbound (Luma -> Bytewise): live pushes via ingestLumaEvent + catch-up pull from Luma /outbound.
// - Echo-loop prevention: Luma-originated mutations use origin="luma" and silent native mirror updates.
// Active only inside the native Android Capacitor app; strict no-op in browsers.
(function () {
  'use strict';

  var C = window.Curriculum, S = window.Store, A = window.State;
  var EPOCH_KEY = 'lumaSyncEpoch';
  var RESET_KEY = 'lumaNeedsFullSync';
  var MIGRATED_KEY = 'lumaHistoryMigratedAt';
  var PLAN_PREFIX = 'plan:';
  var ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
  var cachedEpoch = null;
  var bootDone = false;
  var drainChain = Promise.resolve();

  function isNative() {
    var cap = window.Capacitor;
    return !!(cap && typeof cap.isNativePlatform === 'function' && cap.isNativePlatform());
  }

  function bridge() {
    var cap = window.Capacitor;
    return cap && cap.Plugins && cap.Plugins.LumaSyncBridge ? cap.Plugins.LumaSyncBridge : null;
  }

  function uuid() {
    if (window.crypto && typeof window.crypto.randomUUID === 'function') {
      return window.crypto.randomUUID();
    }
    var bytes = new Uint8Array(16);
    if (window.crypto && typeof window.crypto.getRandomValues === 'function') {
      window.crypto.getRandomValues(bytes);
    } else {
      for (var i = 0; i < 16; i++) { bytes[i] = Math.floor(Math.random() * 256); }
    }
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    var hex = [];
    for (var j = 0; j < 16; j++) { hex.push((bytes[j] + 0x100).toString(16).slice(1)); }
    return hex.slice(0, 4).join('') + '-' + hex.slice(4, 6).join('') + '-' + hex.slice(6, 8).join('') + '-' + hex.slice(8, 10).join('') + '-' + hex.slice(10, 16).join('');
  }

  function ensureEpoch() {
    if (cachedEpoch) { return Promise.resolve(cachedEpoch); }
    if (!S || typeof S.one !== 'function') {
      cachedEpoch = uuid();
      return Promise.resolve(cachedEpoch);
    }
    return S.one('meta', EPOCH_KEY).then(function (row) {
      if (row && row.value) {
        cachedEpoch = String(row.value);
        return cachedEpoch;
      }
      var fresh = uuid();
      cachedEpoch = fresh;
      return S.put('meta', { key: EPOCH_KEY, value: fresh }).then(function () { return fresh; });
    }).catch(function () {
      cachedEpoch = cachedEpoch || uuid();
      return cachedEpoch;
    });
  }

  function isValidDateKey(s) {
    if (typeof s !== 'string' || !ISO_DATE_RE.test(s)) { return false; }
    var p = s.split('-'), y = +p[0], mo = +p[1], d = +p[2];
    if (mo < 1 || mo > 12 || d < 1 || d > 31) { return false; }
    var dt = new Date(y, mo - 1, d);
    return dt.getFullYear() === y && dt.getMonth() === mo - 1 && dt.getDate() === d;
  }

  function shiftDate(key, offset) {
    if (window.U && typeof U.keyShift === 'function') { return U.keyShift(key, offset); }
    var p = key.split('-');
    var dt = new Date(+p[0], +p[1] - 1, +p[2] + offset);
    var mm = dt.getMonth() + 1, dd = dt.getDate();
    return dt.getFullYear() + '-' + (mm < 10 ? '0' + mm : mm) + '-' + (dd < 10 ? '0' + dd : dd);
  }

  function todayKey() {
    if (window.U && typeof U.todayKey === 'function') { return U.todayKey(); }
    var dt = new Date(), mm = dt.getMonth() + 1, dd = dt.getDate();
    return dt.getFullYear() + '-' + (mm < 10 ? '0' + mm : mm) + '-' + (dd < 10 ? '0' + dd : dd);
  }

  function resolveDayNumber(payload, ev) {
    var d = parseInt(payload && payload.day, 10);
    if (d >= 1 && d <= ((C && C.total) || 9999)) { return d; }
    d = parseInt(ev && ev.day, 10);
    if (d >= 1 && d <= ((C && C.total) || 9999)) { return d; }
    var sid = String((payload && payload.sessionId) || (ev && ev.sessionId) || '');
    var sm = sid.match(/^D0*(\d+)$/i);
    if (sm) {
      d = parseInt(sm[1], 10);
      if (d >= 1 && d <= ((C && C.total) || 9999)) { return d; }
    }
    var pid = String((payload && payload.planItemId) || (ev && ev.planItemId) || '');
    var pm = pid.match(/:(\d+)$/);
    if (pm) {
      d = parseInt(pm[1], 10);
      if (d >= 1 && d <= ((C && C.total) || 9999)) { return d; }
    }
    return 0;
  }

  // Enrich a Bytewise completion record with permanent curriculum identifiers while preserving permanent completion id.
  function enrichRecord(rec) {
    if (!rec || typeof rec.day !== 'number') { return null; }
    var s = C && typeof C.session === 'function' ? C.session(rec.day) : null;
    var mod = s && s.moduleId && C && typeof C.module === 'function' ? C.module(s.moduleId) : null;
    var top = s && s.topicId && C && typeof C.topic === 'function' ? C.topic(s.topicId) : null;
    var completedAt = rec.completedAt ? String(rec.completedAt) : new Date().toISOString();
    var localDate = rec.localDate ? String(rec.localDate) : (window.U && U.key ? U.key(completedAt) : completedAt.slice(0, 10));
    var localTime = rec.localTime ? String(rec.localTime) : (window.U && U.time ? U.time(completedAt) : '');
    return {
      completionId: Number(rec.id),
      day: Number(rec.day),
      sessionId: s && s.id ? String(s.id) : ('D' + String(rec.day).padStart(4, '0')),
      moduleId: s && s.moduleId ? String(s.moduleId) : '',
      moduleName: (mod && mod.name) || (s && s.module) || '',
      topicId: s && s.topicId ? String(s.topicId) : '',
      topicName: (top && top.name) || (s && s.topic) || '',
      title: (s && s.title) || ('Day ' + rec.day),
      phase: (s && s.phase) || '',
      completedAt: completedAt,
      localDate: localDate,
      localTime: localTime,
      reopenedAt: rec.reopenedAt ? String(rec.reopenedAt) : null,
      isActive: !rec.reopenedAt
    };
  }

  // Normalize a saved plan record (v2 schedule OR legacy v1 flat days + perDay) into date-wise entries.
  function normalizePlanSchedule(rec, mod) {
    if (!rec) { return []; }
    var minD = mod ? mod.startDay : 1;
    var maxD = mod ? mod.endDay : ((C && C.total) || 9999);
    var seen = {}, byDate = {}, order = [];
    if (Array.isArray(rec.schedule) && rec.schedule.length) {
      rec.schedule.forEach(function (entry) {
        if (!entry || !isValidDateKey(entry.date)) { return; }
        var list = Array.isArray(entry.sessions) ? entry.sessions : [];
        var clean = [];
        list.forEach(function (raw) {
          var d = parseInt(raw, 10);
          if (d >= minD && d <= maxD && !seen[d]) { seen[d] = true; clean.push(d); }
        });
        if (!clean.length) { return; }
        if (!byDate[entry.date]) {
          byDate[entry.date] = { date: entry.date, sessions: [], focus: '' };
          order.push(entry.date);
        }
        clean.forEach(function (d) { byDate[entry.date].sessions.push(d); });
        if (entry.focus && !byDate[entry.date].focus) {
          byDate[entry.date].focus = String(entry.focus).trim().slice(0, 120);
        }
      });
      return order.sort().map(function (dk) { return byDate[dk]; });
    }
    if (Array.isArray(rec.days) && rec.days.length) {
      var start = isValidDateKey(rec.startDate) ? rec.startDate : todayKey();
      var per = Math.max(1, parseInt(rec.perDay, 10) || 2);
      var cleanDays = rec.days.map(function (x) { return parseInt(x, 10); })
        .filter(function (d) { if (d >= minD && d <= maxD && !seen[d]) { seen[d] = true; return true; } return false; });
      var out = [];
      for (var i = 0; i < cleanDays.length; i += per) {
        out.push({ date: shiftDate(start, out.length), sessions: cleanDays.slice(i, i + per), focus: '' });
      }
      return out;
    }
    return [];
  }

  function scheduleDaysList(schedule) {
    var out = [], seen = {};
    (schedule || []).forEach(function (e) {
      (e.sessions || []).forEach(function (d) {
        if (!seen[d]) { seen[d] = true; out.push(d); }
      });
    });
    return out;
  }

  // Convert all saved Bytewise module plans into canonical planned lecture rows for Luma.
  function buildPlannedItemsFromMeta(metaRows) {
    var items = [];
    var seenIds = {};
    (metaRows || []).forEach(function (rec) {
      if (!rec || typeof rec.key !== 'string' || rec.key.indexOf(PLAN_PREFIX) !== 0 || !rec.moduleId) { return; }
      var mod = C && typeof C.module === 'function' ? C.module(rec.moduleId) : null;
      var sched = normalizePlanSchedule(rec, mod);
      var planUpdatedAt = String(rec.updatedAt || rec.savedAt || '');
      var planReason = String(rec.reason || '').slice(0, 600);
      sched.forEach(function (entry) {
        var totalInDay = entry.sessions.length;
        entry.sessions.forEach(function (dayNum, idx) {
          var s = C && typeof C.session === 'function' ? C.session(dayNum) : null;
          var top = s && s.topicId && C && typeof C.topic === 'function' ? C.topic(s.topicId) : null;
          var modId = String(rec.moduleId);
          var planItemId = modId + ':' + entry.date + ':' + dayNum;
          if (seenIds[planItemId]) { return; }
          seenIds[planItemId] = true;
          items.push({
            planItemId: planItemId,
            moduleId: modId,
            moduleName: (mod && mod.name) || (s && s.module) || modId,
            scheduledDate: entry.date,
            day: Number(dayNum),
            sessionId: s && s.id ? String(s.id) : ('D' + String(dayNum).padStart(4, '0')),
            topicId: s && s.topicId ? String(s.topicId) : '',
            topicName: (top && top.name) || (s && s.topic) || '',
            title: (s && s.title) || ('Day ' + dayNum),
            phase: (s && s.phase) || (mod && mod.phase) || '',
            estimatedTime: (s && s.time) ? String(s.time) : '',
            dayFocus: entry.focus || '',
            orderInDay: idx,
            sessionsInDay: totalInDay,
            planReason: planReason,
            planUpdatedAt: planUpdatedAt
          });
        });
      });
    });
    items.sort(function (a, b) {
      if (a.scheduledDate !== b.scheduledDate) { return a.scheduledDate < b.scheduledDate ? -1 : 1; }
      if (a.moduleId !== b.moduleId) { return a.moduleId < b.moduleId ? -1 : 1; }
      return a.orderInDay - b.orderInDay;
    });
    return items;
  }

  function findPlanItemIdForDay(day, metaRows) {
    var items = buildPlannedItemsFromMeta(metaRows);
    for (var i = 0; i < items.length; i++) {
      if (items[i].day === day) { return items[i].planItemId; }
    }
    return '';
  }

  function getPlannedLectures() {
    if (!S || typeof S.all !== 'function') { return Promise.resolve([]); }
    var waitReady = C && C.ready ? C.ready : Promise.resolve();
    return waitReady.then(function () { return S.all('meta'); })
      .then(buildPlannedItemsFromMeta)
      .catch(function () { return []; });
  }

  function safeCall(method, payload) {
    if (!isNative()) { return Promise.resolve(null); }
    var b = bridge();
    if (!b || typeof b[method] !== 'function') { return Promise.resolve(null); }
    try {
      return Promise.resolve(b[method](payload || {})).catch(function () { return null; });
    } catch (e) {
      return Promise.resolve(null);
    }
  }

  // ---------- Outbound (Bytewise -> Luma) ----------
  function onCompleted(rec) {
    if (!isNative() || !rec) { return Promise.resolve(null); }
    var enriched = enrichRecord(rec);
    if (!enriched || !isFinite(enriched.completionId)) { return Promise.resolve(null); }
    return ensureEpoch().then(function (epoch) {
      return safeCall('recordCompletion', {
        epoch: epoch,
        record: enriched
      });
    }).catch(function () { return null; });
  }

  function mirrorCompletionSilent(rec) {
    if (!isNative() || !rec) { return Promise.resolve(null); }
    var enriched = enrichRecord(rec);
    if (!enriched || !isFinite(enriched.completionId)) { return Promise.resolve(null); }
    return ensureEpoch().then(function (epoch) {
      return safeCall('mirrorCompletionSilent', {
        epoch: epoch,
        record: enriched
      });
    }).catch(function () { return null; });
  }

  function onReopened(recs, reopenedAt) {
    if (!isNative() || !Array.isArray(recs) || !recs.length) { return Promise.resolve(null); }
    var list = recs.map(function (r) {
      var copy = Object.assign({}, r, { reopenedAt: r.reopenedAt || reopenedAt });
      return enrichRecord(copy);
    }).filter(function (x) { return x && isFinite(x.completionId); });
    if (!list.length) { return Promise.resolve(null); }
    return ensureEpoch().then(function (epoch) {
      return safeCall('recordReopen', {
        epoch: epoch,
        reopenedAt: String(reopenedAt || new Date().toISOString()),
        records: list
      });
    }).catch(function () { return null; });
  }

  function mirrorReopenSilent(recs, reopenedAt) {
    if (!isNative() || !Array.isArray(recs) || !recs.length) { return Promise.resolve(null); }
    var list = recs.map(function (r) {
      var copy = Object.assign({}, r, { reopenedAt: r.reopenedAt || reopenedAt });
      return enrichRecord(copy);
    }).filter(function (x) { return x && isFinite(x.completionId); });
    if (!list.length) { return Promise.resolve(null); }
    return ensureEpoch().then(function (epoch) {
      return safeCall('mirrorReopenSilent', {
        epoch: epoch,
        reopenedAt: String(reopenedAt || new Date().toISOString()),
        records: list
      });
    }).catch(function () { return null; });
  }

  function onReviewOrNoteSaved(day, sessionRec, eventType) {
    if (!isNative() || !day || !sessionRec) { return Promise.resolve(null); }
    var evType = eventType === 'SESSION_NOTE_UPDATED' ? 'SESSION_NOTE_UPDATED' : 'SESSION_REVIEW_UPDATED';
    var waitReady = C && C.ready ? C.ready : Promise.resolve();
    return Promise.all([waitReady, ensureEpoch(), S && S.all ? S.all('meta').catch(function () { return []; }) : Promise.resolve([])])
      .then(function (all) {
        var epoch = all[1];
        var metaRows = all[2];
        var s = C && typeof C.session === 'function' ? C.session(day) : null;
        var sessionId = s && s.id ? String(s.id) : ('D' + String(day).padStart(4, '0'));
        var comp = A && typeof A.completion === 'function' ? A.completion(day) : null;
        var planItemId = findPlanItemIdForDay(day, metaRows);
        var ratingVal = (typeof sessionRec.rating === 'number' && isFinite(sessionRec.rating)) ? sessionRec.rating : null;
        var undVal = (typeof sessionRec.understandingRating === 'number' && isFinite(sessionRec.understandingRating)) ? sessionRec.understandingRating : null;
        var payload = {
          reviewId: sessionRec.reviewId ? String(sessionRec.reviewId) : ('bw_rev_' + sessionId),
          day: Number(day),
          sessionId: sessionId,
          planItemId: planItemId,
          title: (s && s.title) || ('Day ' + day),
          dateIso: sessionRec.dateIso || (comp && comp.localDate) || todayKey(),
          rating: ratingVal,
          understandingRating: undVal,
          difficulty: String(sessionRec.difficulty || ''),
          writtenReview: String(sessionRec.writtenReview || sessionRec.review || ''),
          keyTakeaways: String(sessionRec.keyTakeaways || ''),
          whatWasLearned: String(sessionRec.whatWasLearned || ''),
          needsRevision: !!(sessionRec.needsRevision || sessionRec.checkStatus === 'review'),
          personalNotes: String(sessionRec.personalNotes || sessionRec.notes || sessionRec.whatDid || ''),
          goodThings: String(sessionRec.goodThings || ''),
          badThings: String(sessionRec.badThings || sessionRec.remarks || ''),
          tagsCsv: String(sessionRec.tagsCsv || (sessionId + ', Bytewise')),
          updatedAt: String(sessionRec.updatedAt || new Date().toISOString())
        };
        return safeCall('recordReviewOrNote', {
          epoch: epoch,
          eventType: evType,
          day: Number(day),
          payload: payload
        });
      }).catch(function () { return null; });
  }

  function syncPlans(reason, opts) {
    if (!isNative()) { return Promise.resolve(null); }
    if (!S || typeof S.all !== 'function') { return Promise.resolve(null); }
    var silent = !!(opts && opts.silent);
    var waitReady = C && C.ready ? C.ready : Promise.resolve();
    return Promise.all([waitReady, ensureEpoch(), S.all('meta').catch(function () { return []; })])
      .then(function (all) {
        var epoch = all[1];
        var items = buildPlannedItemsFromMeta(all[2]);
        return safeCall('syncPlans', {
          epoch: epoch,
          reason: String(reason || 'plan-updated'),
          silent: silent,
          items: items
        });
      }).catch(function () { return null; });
  }

  // ---------- Inbound (Luma -> Bytewise v2) ----------
  function updatePlanMetaFromLuma(day, mutator, reason) {
    if (!S || typeof S.one !== 'function' || typeof S.put !== 'function') { return Promise.resolve(); }
    var s = C && typeof C.session === 'function' ? C.session(day) : null;
    if (!s || !s.moduleId) { return Promise.resolve(); }
    var mod = C && typeof C.module === 'function' ? C.module(s.moduleId) : null;
    var key = PLAN_PREFIX + s.moduleId;
    return S.one('meta', key).then(function (existing) {
      var rec = existing ? Object.assign({}, existing) : null;
      var changed = mutator(rec, s, mod, key);
      if (!changed || !changed.record) { return; }
      return S.put('meta', changed.record).then(function () {
        return syncPlans(reason || 'luma-inbound', { silent: true });
      });
    }).catch(function () {});
  }

  function applyLumaScheduled(day, payload) {
    var schedDate = isValidDateKey(payload.scheduledDate) ? payload.scheduledDate : '';
    return updatePlanMetaFromLuma(day, function (rec, s, mod, key) {
      var nowIso = new Date().toISOString();
      if (!rec) {
        if (!schedDate) { return null; }
        rec = {
          key: key,
          moduleId: s.moduleId,
          version: 2,
          mode: 'datewise',
          startDate: schedDate,
          days: [day],
          skip: [],
          schedule: [{ date: schedDate, sessions: [day], focus: '' }],
          perDay: 1,
          suggestedPerDay: 1,
          reason: '',
          savedAt: nowIso,
          updatedAt: nowIso,
          sessionMeta: {}
        };
      } else {
        var sched = normalizePlanSchedule(rec, mod);
        if (schedDate) {
          var alreadyOnDate = false;
          sched.forEach(function (entry) {
            if (entry.date === schedDate && entry.sessions.indexOf(day) !== -1) { alreadyOnDate = true; }
          });
          if (!alreadyOnDate) {
            sched.forEach(function (entry) {
              entry.sessions = entry.sessions.filter(function (x) { return x !== day; });
            });
            sched = sched.filter(function (entry) { return entry.sessions.length > 0; });
            var target = null;
            for (var i = 0; i < sched.length; i++) {
              if (sched[i].date === schedDate) { target = sched[i]; break; }
            }
            if (!target) {
              target = { date: schedDate, sessions: [], focus: '' };
              sched.push(target);
            }
            target.sessions.push(day);
            sched.sort(function (a, b) { return a.date < b.date ? -1 : (a.date > b.date ? 1 : 0); });
          }
        }
        var flat = scheduleDaysList(sched);
        rec.version = 2;
        rec.mode = 'datewise';
        rec.schedule = sched;
        rec.days = flat;
        if (sched.length) { rec.startDate = sched[0].date; }
        rec.perDay = sched.length ? Math.max(1, Math.round(flat.length / sched.length)) : (rec.perDay || 1);
        rec.updatedAt = payload.updatedAt || nowIso;
      }

      var sm = Object.assign({}, rec.sessionMeta || {});
      var prev = Object.assign({}, sm[String(day)] || {});
      sm[String(day)] = Object.assign(prev, {
        planItemId: payload.planItemId || prev.planItemId || (s.moduleId + ':' + (schedDate || prev.scheduledDate || todayKey()) + ':' + day),
        scheduledDate: schedDate || prev.scheduledDate || '',
        startTimeMinutes: typeof payload.startTimeMinutes === 'number' ? payload.startTimeMinutes : prev.startTimeMinutes,
        endTimeMinutes: typeof payload.endTimeMinutes === 'number' ? payload.endTimeMinutes : prev.endTimeMinutes,
        durationLimitMinutes: typeof payload.durationLimitMinutes === 'number' ? payload.durationLimitMinutes : prev.durationLimitMinutes,
        remindBeforeMinutes: typeof payload.remindBeforeMinutes === 'number' ? payload.remindBeforeMinutes : prev.remindBeforeMinutes,
        useFlashStart: typeof payload.useFlashStart === 'boolean' ? payload.useFlashStart : prev.useFlashStart,
        useFlashEnd: typeof payload.useFlashEnd === 'boolean' ? payload.useFlashEnd : prev.useFlashEnd,
        alarmMode: payload.alarmMode ? String(payload.alarmMode) : (prev.alarmMode || ''),
        updatedAt: payload.updatedAt || nowIso,
        missed: false,
        missedAt: null
      });
      rec.sessionMeta = sm;
      return { record: rec };
    }, 'luma-scheduled');
  }

  function applyLumaMissed(day, payload) {
    return updatePlanMetaFromLuma(day, function (rec, s, mod, key) {
      if (!rec) {
        // Still record missed status even if no plan exists for this module yet.
        var schedDate = isValidDateKey(payload.scheduledDate) ? payload.scheduledDate : todayKey();
        var nowIso = new Date().toISOString();
        rec = {
          key: key,
          moduleId: s.moduleId,
          version: 2,
          mode: 'datewise',
          startDate: schedDate,
          days: [day],
          skip: [],
          schedule: [{ date: schedDate, sessions: [day], focus: '' }],
          perDay: 1,
          suggestedPerDay: 1,
          reason: '',
          savedAt: nowIso,
          updatedAt: nowIso,
          sessionMeta: {}
        };
      }
      var sm = Object.assign({}, rec.sessionMeta || {});
      var prev = Object.assign({}, sm[String(day)] || {});
      sm[String(day)] = Object.assign(prev, {
        planItemId: payload.planItemId || prev.planItemId || '',
        scheduledDate: isValidDateKey(payload.scheduledDate) ? payload.scheduledDate : (prev.scheduledDate || ''),
        missed: true,
        missedAt: payload.missedAt || new Date().toISOString(),
        penaltyPoints: typeof payload.penaltyPoints === 'number' ? payload.penaltyPoints : (prev.penaltyPoints || 0)
      });
      rec.sessionMeta = sm;
      return { record: rec };
    }, 'luma-missed');
  }

  function clearMissedFlagFromLuma(day) {
    return updatePlanMetaFromLuma(day, function (rec) {
      if (!rec || !rec.sessionMeta || !rec.sessionMeta[String(day)] || !rec.sessionMeta[String(day)].missed) { return null; }
      var sm = Object.assign({}, rec.sessionMeta);
      sm[String(day)] = Object.assign({}, sm[String(day)], { missed: false, missedAt: null });
      rec.sessionMeta = sm;
      return { record: rec };
    }, 'luma-completed');
  }

  function applyLumaReviewSaved(day, payload) {
    if (!A || typeof A.saveSession !== 'function') { return Promise.resolve(); }
    var patch = {
      reviewId: payload.reviewId ? String(payload.reviewId) : undefined,
      dateIso: payload.dateIso ? String(payload.dateIso) : undefined,
      rating: (typeof payload.rating === 'number' && isFinite(payload.rating)) ? payload.rating : undefined,
      understandingRating: (typeof payload.understandingRating === 'number' && isFinite(payload.understandingRating)) ? payload.understandingRating : undefined,
      difficulty: payload.difficulty !== undefined ? String(payload.difficulty || '') : undefined,
      writtenReview: payload.writtenReview !== undefined ? String(payload.writtenReview || '') : undefined,
      keyTakeaways: payload.keyTakeaways !== undefined ? String(payload.keyTakeaways || '') : undefined,
      whatWasLearned: payload.whatWasLearned !== undefined ? String(payload.whatWasLearned || '') : undefined,
      needsRevision: typeof payload.needsRevision === 'boolean' ? payload.needsRevision : undefined,
      personalNotes: payload.personalNotes !== undefined ? String(payload.personalNotes || '') : undefined,
      goodThings: payload.goodThings !== undefined ? String(payload.goodThings || '') : undefined,
      badThings: payload.badThings !== undefined ? String(payload.badThings || '') : undefined,
      tagsCsv: payload.tagsCsv !== undefined ? String(payload.tagsCsv || '') : undefined,
      reviewUpdatedAt: payload.updatedAt ? String(payload.updatedAt) : new Date().toISOString()
    };
    if (patch.writtenReview !== undefined) { patch.review = patch.writtenReview; }
    if (patch.personalNotes !== undefined) { patch.notes = patch.personalNotes; patch.whatDid = patch.personalNotes; }
    if (patch.badThings !== undefined && patch.badThings) { patch.remarks = patch.badThings; }
    // Remove undefined keys so existing fields aren't wiped if omitted
    Object.keys(patch).forEach(function (k) { if (patch[k] === undefined) { delete patch[k]; } });
    return A.saveSession(day, patch, { origin: 'luma' });
  }

  function applyInboundLumaEvent(ev) {
    if (!ev || !ev.eventType) { return Promise.resolve(false); }
    var payload = null;
    try {
      payload = typeof ev.payloadJson === 'string' ? JSON.parse(ev.payloadJson) : ev.payloadJson;
    } catch (e) {
      return Promise.resolve(true); // malformed payload — mark applied so it doesn't stall queue
    }
    if (!payload || typeof payload !== 'object') { return Promise.resolve(true); }
    var day = resolveDayNumber(payload, ev);
    if (!day) { return Promise.resolve(true); }

    switch (ev.eventType) {
      case 'LUMA_SESSION_COMPLETED':
        return A.markDone(day, {
          origin: 'luma',
          completedAt: payload.completedAt || null,
          localDate: payload.localDate || null,
          localTime: payload.localTime || null
        }).then(function () { return clearMissedFlagFromLuma(day); }).then(function () { return true; });

      case 'LUMA_SESSION_REOPENED':
        return A.reopen(day, {
          origin: 'luma',
          reopenedAt: payload.reopenedAt || payload.completedAt || null
        }).then(function () { return true; });

      case 'LUMA_SESSION_SCHEDULED':
        return applyLumaScheduled(day, payload).then(function () { return true; });

      case 'LUMA_SESSION_REVIEW_SAVED':
        return applyLumaReviewSaved(day, payload).then(function () { return true; });

      case 'LUMA_SESSION_MISSED':
        return applyLumaMissed(day, payload).then(function () { return true; });

      default:
        return Promise.resolve(true);
    }
  }

  function drainInboundEvents() {
    if (!isNative()) { return Promise.resolve(0); }
    drainChain = drainChain.then(function () {
      var waitReady = (C && A && C.ready && A.ready) ? Promise.all([C.ready, A.ready]) : Promise.resolve();
      return waitReady.then(function () {
        return safeCall('getPendingInboundEvents', { limit: 200 });
      }).then(function (res) {
        var events = (res && Array.isArray(res.events)) ? res.events : [];
        if (!events.length) { return 0; }
        var appliedIds = [];
        var chain = Promise.resolve();
        events.forEach(function (ev) {
          chain = chain.then(function () {
            return applyInboundLumaEvent(ev).then(function (ok) {
              if (ok && ev.eventId) { appliedIds.push(String(ev.eventId)); }
            }).catch(function () {});
          });
        });
        return chain.then(function () {
          if (!appliedIds.length) { return 0; }
          return safeCall('markInboundEventsApplied', { eventIds: appliedIds }).then(function () {
            window.dispatchEvent(new CustomEvent('cur-changed', { detail: { origin: 'luma', count: appliedIds.length } }));
            return appliedIds.length;
          });
        });
      }).catch(function () { return 0; });
    });
    return drainChain;
  }

  function pullAndApplyLumaEvents() {
    if (!isNative()) { return Promise.resolve(0); }
    return safeCall('pullLumaOutbound', {}).then(function () {
      return drainInboundEvents();
    }).catch(function () { return 0; });
  }

  function syncFullHistory(reason, forceReset) {
    if (!isNative()) { return Promise.resolve(null); }
    if (!C || !A || typeof A.allCompletions !== 'function') { return Promise.resolve(null); }
    return Promise.all([C.ready, A.ready, ensureEpoch(), S.one('meta', RESET_KEY).catch(function () { return null; }), S.one('meta', MIGRATED_KEY).catch(function () { return null; })])
      .then(function (all) {
        var epoch = all[2];
        var resetRow = all[3];
        var migratedRow = all[4];
        var needsReset = !!(forceReset || (resetRow && resetRow.value));
        var effectiveReason = reason || (needsReset ? 'backup-restore' : (!migratedRow ? 'initial-migration' : 'boot-reconcile'));

        // Pull and apply any pending Luma changes first (unless doing a backup restore reset).
        var preStep = needsReset ? Promise.resolve(0) : pullAndApplyLumaEvents();
        return preStep.then(function () {
          var records = A.allCompletions()
            .map(enrichRecord)
            .filter(function (x) { return x && isFinite(x.completionId); })
            .sort(function (a, b) { return a.completionId - b.completionId; });

          return safeCall('syncSnapshot', {
            epoch: epoch,
            reason: effectiveReason,
            reset: needsReset,
            totalSessions: C.total || 1179,
            records: records
          }).then(function (res) {
            var tasks = [];
            if (needsReset) { tasks.push(S.del('meta', RESET_KEY).catch(function () {})); }
            if (!migratedRow) { tasks.push(S.put('meta', { key: MIGRATED_KEY, value: new Date().toISOString() }).catch(function () {})); }
            tasks.push(syncPlans(effectiveReason).catch(function () { return null; }));
            return Promise.all(tasks).then(function () { return res; });
          });
        });
      }).catch(function () { return null; });
  }

  // Called by Settings > Restore backup right after IndexedDB stores are replaced, prior to reload.
  function markRestored() {
    var nextEpoch = uuid();
    cachedEpoch = nextEpoch;
    if (!S || typeof S.put !== 'function') { return Promise.resolve(nextEpoch); }
    return Promise.all([
      S.put('meta', { key: EPOCH_KEY, value: nextEpoch }),
      S.put('meta', { key: RESET_KEY, value: new Date().toISOString() })
    ]).then(function () { return nextEpoch; }).catch(function () { return nextEpoch; });
  }

  function flush() {
    return safeCall('flushPending', { force: true });
  }

  function status() {
    return safeCall('getStatus', {});
  }

  function syncNow() {
    if (!isNative()) { return Promise.resolve({ ok: false, reason: 'not_native' }); }
    return pullAndApplyLumaEvents()
      .then(function (appliedCount) {
        return flush().then(function () { return status(); }).then(function (st) {
          return Object.assign({ ok: true, appliedInbound: appliedCount || 0 }, st || {});
        });
      }).catch(function () { return { ok: false }; });
  }

  // Subscribe to live inbound pushes from Luma when Bytewise is open.
  function attachLiveListener() {
    if (!isNative()) { return; }
    var b = bridge();
    if (b && typeof b.addListener === 'function') {
      try {
        b.addListener('lumaInboundEvents', function () {
          drainInboundEvents();
        });
      } catch (e) {}
    }
  }

  // Boot reconciliation & historical migration (runs once when Curriculum + State are ready).
  if (C && A && C.ready && A.ready) {
    Promise.all([C.ready, A.ready]).then(function () {
      if (bootDone) { return; }
      bootDone = true;
      attachLiveListener();
      syncFullHistory(null, false);
    }).catch(function () {});
  }

  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'visible') {
      flush();
      pullAndApplyLumaEvents();
    }
  });

  window.LumaSync = {
    isNative: isNative,
    onCompleted: onCompleted,
    mirrorCompletionSilent: mirrorCompletionSilent,
    onReopened: onReopened,
    mirrorReopenSilent: mirrorReopenSilent,
    onReviewOrNoteSaved: onReviewOrNoteSaved,
    syncPlans: syncPlans,
    getPlannedLectures: getPlannedLectures,
    pullAndApplyLumaEvents: pullAndApplyLumaEvents,
    drainInboundEvents: drainInboundEvents,
    syncFullHistory: syncFullHistory,
    syncNow: syncNow,
    markRestored: markRestored,
    flush: flush,
    status: status,
    enrichRecord: enrichRecord
  };
})();
