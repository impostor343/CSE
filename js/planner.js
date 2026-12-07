// Day-wise module planner with ChatGPT:
// 1. Copy a compact, character-limit-safe prompt for one module (with start date & constraints).
// 2. Paste ChatGPT's reply OR import its .json file (supports date-wise schedules & legacy formats).
// 3. Edit the exact date-wise schedule (e.g. 2 sessions on day 1, 3 on day 2), save, and sync to Luma.
// Routes: #plans (today's planned lectures + saved plans), #planner (module picker), #planner/<moduleId> (editor).
// Plans live in the existing 'meta' store (key "plan:<moduleId>"), so no DB upgrade is needed and backups include them.
(function () {
  'use strict';
  var C = window.Curriculum, A = window.State, S = window.Store, h = U.h;
  var root = document.getElementById('planner-root'), plansRoot = document.getElementById('plans-root');
  var PREFIX = 'plan:', plans = {};
  var ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
  var PROMPT_WARN_CHARS = 16000;
  var PROMPT_HIGH_CHARS = 28000;

  // ---------- saved plans ----------
  function isValidDateKey(s) {
    if (typeof s !== 'string' || !ISO_DATE_RE.test(s)) { return false; }
    var p = s.split('-'), y = +p[0], mo = +p[1], d = +p[2];
    if (mo < 1 || mo > 12 || d < 1 || d > 31) { return false; }
    var dt = new Date(y, mo - 1, d);
    return dt.getFullYear() === y && dt.getMonth() === mo - 1 && dt.getDate() === d;
  }

  function dateDiffDays(aKey, bKey) {
    if (!isValidDateKey(aKey) || !isValidDateKey(bKey)) { return 0; }
    var a = aKey.split('-'), b = bKey.split('-');
    var da = Date.UTC(+a[0], +a[1] - 1, +a[2]);
    var db = Date.UTC(+b[0], +b[1] - 1, +b[2]);
    return Math.round((db - da) / 86400000);
  }

  function formatDateShort(key) {
    if (!isValidDateKey(key)) { return key || ''; }
    var p = key.split('-');
    return new Date(+p[0], +p[1] - 1, +p[2]).toLocaleDateString([], { weekday: 'short', day: 'numeric', month: 'short' });
  }

  function formatDateRelative(key) {
    var today = U.todayKey();
    var base = formatDateShort(key);
    if (key === today) { return 'Today · ' + base; }
    if (key === U.keyShift(today, 1)) { return 'Tomorrow · ' + base; }
    if (key === U.keyShift(today, -1)) { return 'Yesterday · ' + base; }
    return base;
  }

  function formatMinutesTime(mins) {
    if (typeof mins !== 'number' || !isFinite(mins) || mins < 0 || mins >= 1440) { return ''; }
    var h24 = Math.floor(mins / 60), m = Math.round(mins % 60);
    var suffix = h24 >= 12 ? 'PM' : 'AM';
    var h12 = h24 % 12;
    if (h12 === 0) { h12 = 12; }
    return h12 + ':' + (m < 10 ? '0' + m : m) + ' ' + suffix;
  }

  function formatAlarmMode(mode) {
    if (!mode) { return ''; }
    var clean = String(mode).replace(/_/g, ' ').toLowerCase();
    return clean.charAt(0).toUpperCase() + clean.slice(1);
  }

  function formatLumaSlot(meta) {
    if (!meta || typeof meta !== 'object') { return ''; }
    var s = formatMinutesTime(meta.startTimeMinutes);
    var e = formatMinutesTime(meta.endTimeMinutes);
    var parts = [];
    if (s && e) { parts.push(s + ' – ' + e); }
    else if (s) { parts.push('Starts ' + s); }
    if (typeof meta.durationLimitMinutes === 'number' && meta.durationLimitMinutes > 0) {
      parts.push(meta.durationLimitMinutes + 'm');
    }
    if (typeof meta.remindBeforeMinutes === 'number' && meta.remindBeforeMinutes > 0) {
      parts.push(meta.remindBeforeMinutes + 'm reminder');
    }
    if (meta.alarmMode) { parts.push(formatAlarmMode(meta.alarmMode)); }
    return parts.join(' · ');
  }

  function sessionMetaOf(plan, dayNum) {
    if (!plan || !plan.sessionMeta || typeof plan.sessionMeta !== 'object') { return null; }
    return plan.sessionMeta[String(dayNum)] || null;
  }

  function isSessionMissed(plan, dayNum) {
    var meta = sessionMetaOf(plan, dayNum);
    return !!(meta && meta.missed && !A.isDone(dayNum));
  }

  function rescheduleSession(moduleId, dayNum, targetDate) {
    var p = plans[moduleId];
    var m = C.module(moduleId);
    if (!p || !m || !isValidDateKey(targetDate)) { return Promise.resolve(); }
    var sched = normalizeSchedule(p, m).map(function (e) {
      return { date: e.date, sessions: e.sessions.filter(function (x) { return x !== dayNum; }), focus: e.focus || '' };
    }).filter(function (e) { return e.sessions.length > 0; });
    var target = null;
    for (var i = 0; i < sched.length; i++) {
      if (sched[i].date === targetDate) { target = sched[i]; break; }
    }
    if (!target) {
      target = { date: targetDate, sessions: [], focus: '' };
      sched.push(target);
    }
    if (target.sessions.indexOf(dayNum) === -1) { target.sessions.push(dayNum); }
    sched.sort(function (a, b) { return a.date < b.date ? -1 : (a.date > b.date ? 1 : 0); });
    var flat = scheduleDays(sched);
    var sm = Object.assign({}, p.sessionMeta || {});
    var prevMeta = Object.assign({}, sm[String(dayNum)] || {});
    sm[String(dayNum)] = Object.assign(prevMeta, {
      scheduledDate: targetDate,
      missed: false,
      missedAt: null,
      updatedAt: new Date().toISOString()
    });
    var updated = Object.assign({}, p, {
      moduleId: m.id,
      version: 2,
      mode: 'datewise',
      startDate: sched.length ? sched[0].date : targetDate,
      days: flat,
      schedule: sched,
      perDay: sched.length ? Math.max(1, Math.round(flat.length / sched.length)) : 1,
      sessionMeta: sm,
      updatedAt: new Date().toISOString()
    });
    return savePlan(updated).then(function () { render(true); });
  }

  function renderSlotAndMissed(plan, dayNum, allowReschedule) {
    var meta = sessionMetaOf(plan, dayNum);
    if (!meta) { return null; }
    var slotText = formatLumaSlot(meta);
    var missed = isSessionMissed(plan, dayNum);
    if (!slotText && !missed) { return null; }
    var row = h('div', { class: 'pl-luma-meta' });
    if (slotText) {
      row.appendChild(h('span', { class: 'pl-slot-pill', text: '◷ ' + slotText }));
    }
    if (missed) {
      row.appendChild(h('span', { class: 'pl-missed-pill', text: 'Missed — Reschedule' }));
      if (allowReschedule && plan && plan.moduleId) {
        var today = U.todayKey();
        var tomorrow = U.keyShift(today, 1);
        var mkBtn = function (label, dateKey) {
          return h('button', {
            type: 'button',
            class: 'pl-resched-btn',
            text: label,
            onclick: function (ev) {
              ev.preventDefault();
              ev.stopPropagation();
              rescheduleSession(plan.moduleId, dayNum, dateKey);
            }
          });
        };
        if (meta.scheduledDate !== today) { row.appendChild(mkBtn('Move to Today', today)); }
        row.appendChild(mkBtn('Move to Tomorrow', tomorrow));
      }
    }
    return row;
  }

  function chunk(days, k) {
    var out = [], step = Math.max(1, k || 1);
    for (var i = 0; i < days.length; i += step) { out.push(days.slice(i, i + step)); }
    return out;
  }

  // Normalize any saved plan (v2 date-wise schedule OR legacy v1 flat days + perDay) into canonical sorted schedule entries.
  function normalizeSchedule(rec, m) {
    if (!rec) { return []; }
    var minD = m ? m.startDay : 1, maxD = m ? m.endDay : (C.total || 9999);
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
      var start = isValidDateKey(rec.startDate) ? rec.startDate : U.todayKey();
      var per = Math.max(1, parseInt(rec.perDay, 10) || 2);
      var cleanDays = rec.days.map(function (x) { return parseInt(x, 10); })
        .filter(function (d) { if (d >= minD && d <= maxD && !seen[d]) { seen[d] = true; return true; } return false; });
      return chunk(cleanDays, per).map(function (g, idx) {
        return { date: U.keyShift(start, idx), sessions: g, focus: '' };
      });
    }
    return [];
  }

  function scheduleDays(schedule) {
    var out = [], seen = {};
    (schedule || []).forEach(function (entry) {
      (entry.sessions || []).forEach(function (d) {
        if (!seen[d]) { seen[d] = true; out.push(d); }
      });
    });
    return out;
  }

  function loadPlans() {
    return S.all('meta').then(function (rows) {
      plans = {};
      rows.forEach(function (r) {
        if (r && typeof r.key === 'string' && r.key.indexOf(PREFIX) === 0 && r.moduleId &&
            ((Array.isArray(r.schedule) && r.schedule.length) || (Array.isArray(r.days) && r.days.length))) {
          plans[r.moduleId] = r;
        }
      });
    }).catch(function () { plans = {}; });
  }

  function notifyLumaPlans(reason) {
    if (window.LumaSync && typeof window.LumaSync.syncPlans === 'function') {
      try { window.LumaSync.syncPlans(reason || 'plan-updated'); } catch (e) {}
    }
  }

  function savePlan(rec) {
    rec.key = PREFIX + rec.moduleId;
    plans[rec.moduleId] = rec;
    return S.put('meta', rec).then(function () {
      notifyLumaPlans('plan-saved');
      window.dispatchEvent(new Event('cur-changed'));
    });
  }

  function deletePlan(id) {
    delete plans[id];
    return S.del('meta', PREFIX + id).then(function () {
      notifyLumaPlans('plan-deleted');
      window.dispatchEvent(new Event('cur-changed'));
    });
  }

  // ---------- small helpers ----------
  function pending(days) { return days.filter(function (d) { var s = A.status(d); return s !== 'completed' && s !== 'skipped'; }); }
  function title(d) { var s = C.session(d); return s ? s.title : 'Day ' + d; }
  function shortText(str, maxLen) {
    if (!str) { return ''; }
    var clean = String(str).replace(/\s+/g, ' ').trim();
    if (clean.length <= maxLen) { return clean; }
    return clean.slice(0, Math.max(10, maxLen - 1)).trim() + '…';
  }
  function compactTime(t) {
    if (!t) { return ''; }
    return String(t).replace(/\bminutes?\b/gi, 'm').replace(/\bmins?\b/gi, 'm').replace(/\bhours?\b/gi, 'h').replace(/\bhrs?\b/gi, 'h').replace(/\s+/g, '');
  }
  function copyText(text) {
    function fallback() {
      return new Promise(function (resolve) {
        var ta = h('textarea', { 'aria-hidden': 'true', style: 'position:fixed;left:-9999px;top:0;opacity:0' });
        ta.value = text; document.body.appendChild(ta);
        ta.focus(); ta.select(); try { ta.setSelectionRange(0, text.length); } catch (e) {}
        var ok = false; try { ok = document.execCommand('copy'); } catch (e2) {}
        ta.remove(); resolve(ok);
      });
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text).then(function () { return true; }, fallback);
    }
    return fallback();
  }
  function downloadJson(filename, obj) {
    var blob = new Blob([JSON.stringify(obj, null, 2)], { type: 'application/json' });
    if (window.NativeFiles && NativeFiles.isNative()) {
      return NativeFiles.shareFile(filename, blob, 'Bytewise study plan');
    }
    var url = URL.createObjectURL(blob);
    var a = h('a', { href: url, download: filename });
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    return Promise.resolve();
  }
  function checkbox(label, on, onChange) {
    var i = h('input', { type: 'checkbox' }); i.checked = !!on;
    i.addEventListener('change', function () { onChange(i.checked); });
    return h('label', { class: 'pl-check' }, i, h('span', { text: label }));
  }

  // ---------- 1. compact, character-limit-safe prompt for ChatGPT ----------
  function buildText(m, opt) {
    var start = isValidDateKey(opt.startDate) ? opt.startDate : U.todayKey();
    var next1 = U.keyShift(start, 1);
    var total = m.endDay - m.startDay + 1;
    var doneDays = [], todoDays = [];
    for (var d = m.startDay; d <= m.endDay; d++) {
      if (A.status(d) === 'completed') { doneDays.push(d); } else { todoDays.push(d); }
    }
    var listDays = opt.skipDone ? todoDays : [];
    if (!opt.skipDone) { for (d = m.startDay; d <= m.endDay; d++) { listDays.push(d); } }

    var exA = listDays.length >= 2 ? [listDays[0], listDays[1]] : [m.startDay, Math.min(m.endDay, m.startDay + 1)];
    var exB = listDays.length >= 5 ? [listDays[2], listDays[3], listDays[4]]
      : (listDays.length >= 3 ? listDays.slice(2) : [Math.min(m.endDay, m.startDay + 2)]);

    var L = [];
    L.push('Act as my Bytewise study planner. Build a realistic DATE-WISE session schedule for ONE module starting ' + start + '.');
    L.push('');
    L.push('Rules:');
    L.push('1. Assign exact Day numbers to specific dates (YYYY-MM-DD). Vary sessions per date by difficulty/time (e.g. 2 heavier sessions on one date, 3 lighter sessions on another) — NOT a flat average.');
    L.push('2. Use only Day numbers listed below. Exclude [DONE] sessions. Put optional/skippable Day numbers in "skip" (never duplicate a Day across dates).');
    L.push('3. Give a brief date-wise explanation, then end with ONE valid JSON code block (and/or downloadable .json file) in this EXACT schema:');
    L.push('```json');
    L.push(JSON.stringify({
      module: m.id,
      startDate: start,
      schedule: [
        { date: start, sessions: exA, focus: 'Short day focus' },
        { date: next1, sessions: exB, focus: 'Short day focus' }
      ],
      skip: [],
      reason: '1-2 sentence plan summary'
    }));
    L.push('```');
    if (opt.note && opt.note.trim()) {
      L.push('My schedule preferences: ' + opt.note.trim());
    }
    L.push('');
    L.push('MODULE: ' + m.id + ' — ' + m.name + ' (Days ' + m.startDay + '-' + m.endDay + ', ' + total + ' total, ' + doneDays.length + ' done)');
    if (m.outcome) { L.push('Outcome: ' + shortText(m.outcome, 180)); }
    if (opt.skipDone && doneDays.length) {
      L.push('Already DONE (excluded): ' + doneDays.join(','));
    }

    // Dynamic per-line task limit so large modules stay comfortably copyable
    var taskBudget = listDays.length > 45 ? 70 : (listDays.length > 25 ? 95 : 130);
    var practiceBudget = listDays.length > 35 ? 60 : 100;
    var cols = 'Day|Title|Topic|Est' + (opt.task ? '|Task' : '') + (opt.practice ? '|Practice' : '');
    L.push('SESSIONS (' + cols + '):');

    listDays.forEach(function (dayNum) {
      var s = C.session(dayNum); if (!s) { return; }
      var doneTag = (!opt.skipDone && A.status(dayNum) === 'completed') ? '[DONE] ' : '';
      var parts = [
        'D' + dayNum,
        doneTag + shortText(s.title, 78),
        shortText(s.topic || '', 44),
        compactTime(s.time || '')
      ];
      if (opt.task) { parts.push(shortText(s.task || '', taskBudget)); }
      if (opt.practice) { parts.push(shortText(s.practice || '', practiceBudget)); }
      L.push(parts.join('|'));
    });

    return L.join('\n');
  }

  // ---------- 2. parsing ChatGPT reply or uploaded .json file ----------
  function expand(v, out) {
    if (typeof v === 'number' && isFinite(v)) { out.push(Math.round(v)); return; }
    if (typeof v !== 'string') { return; }
    var re = /(\d+)\s*(?:[-\u2013\u2014]|to)\s*(\d+)|(\d+)/g, mt, i;
    while ((mt = re.exec(v))) {
      if (mt[3]) { out.push(+mt[3]); }
      else {
        var a = +mt[1], b = +mt[2];
        if (b >= a && b - a <= 400) { for (i = a; i <= b; i++) { out.push(i); } }
      }
    }
  }
  function toDays(v) {
    var out = [];
    if (Array.isArray(v)) {
      v.forEach(function (x) {
        if (x && typeof x === 'object') {
          var inner = pick(x, ['day', 'dayNumber', 'id', 'session']);
          if (inner !== undefined) { expand(inner, out); }
        } else { expand(x, out); }
      });
    } else { expand(v, out); }
    return out;
  }
  function jsonCandidates(text) {
    var out = [], start, i, depth, inStr, esc, c;
    // Also check if entire text is a JSON array or object directly
    var trimmed = text.trim();
    if (trimmed.charAt(0) === '[' || trimmed.charAt(0) === '{') { out.push(trimmed); }
    for (start = text.indexOf('{'); start !== -1; start = text.indexOf('{', start + 1)) {
      depth = 0; inStr = false; esc = false;
      for (i = start; i < text.length; i++) {
        c = text.charAt(i);
        if (inStr) { if (esc) { esc = false; } else if (c === '\\') { esc = true; } else if (c === '"') { inStr = false; } }
        else if (c === '"') { inStr = true; } else if (c === '{') { depth++; }
        else if (c === '}') { depth--; if (depth === 0) { out.push(text.slice(start, i + 1)); break; } }
      }
    }
    return out;
  }
  function pick(o, names) {
    if (!o || typeof o !== 'object') { return undefined; }
    for (var i = 0; i < names.length; i++) { if (o[names[i]] !== undefined) { return o[names[i]]; } }
    return undefined;
  }

  function extractPlanObject(parsed, m) {
    if (!parsed || typeof parsed !== 'object') { return null; }
    if (Array.isArray(parsed)) {
      var matched = null, firstValid = null;
      parsed.forEach(function (item) {
        var o = extractPlanObject(item, m);
        if (!o) { return; }
        if (!firstValid) { firstValid = o; }
        if (o.module && String(o.module).toUpperCase() === String(m.id).toUpperCase()) { matched = o; }
      });
      return matched || firstValid;
    }
    if (Array.isArray(parsed.plans)) { return extractPlanObject(parsed.plans, m); }
    var hasSched = pick(parsed, ['schedule', 'plan', 'dayWise', 'day_wise', 'daily', 'daysPlan']) !== undefined;
    var hasCover = pick(parsed, ['cover', 'days', 'sessions', 'include', 'study']) !== undefined;
    if (hasSched || hasCover) { return parsed; }
    return null;
  }

  function parseScheduleFromObject(o, m, fallbackStart) {
    var rawSched = pick(o, ['schedule', 'plan', 'dayWise', 'day_wise', 'daily', 'daysPlan']);
    var baseStart = pick(o, ['startDate', 'start_date', 'start']);
    var startKey = isValidDateKey(baseStart) ? baseStart : (isValidDateKey(fallbackStart) ? fallbackStart : U.todayKey());
    var entries = [];

    if (Array.isArray(rawSched)) {
      rawSched.forEach(function (item, idx) {
        if (!item || typeof item !== 'object') { return; }
        var rawDate = pick(item, ['date', 'localDate', 'dayDate', 'scheduledDate']);
        var dateKey = null;
        if (typeof rawDate === 'string') {
          var mIso = rawDate.match(/\d{4}-\d{2}-\d{2}/);
          if (mIso && isValidDateKey(mIso[0])) { dateKey = mIso[0]; }
        }
        if (!dateKey) {
          var rel = parseInt(pick(item, ['studyDay', 'dayIndex', 'dayNumber', 'day', 'offset']), 10);
          if (isFinite(rel) && rel >= 1 && rel <= 365) { dateKey = U.keyShift(startKey, rel - 1); }
          else { dateKey = U.keyShift(startKey, idx); }
        }
        var sessVal = pick(item, ['sessions', 'days', 'sessionDays', 'lectures', 'items', 'cover', 'study']);
        var sess = toDays(sessVal);
        var focus = String(pick(item, ['focus', 'note', 'label', 'title', 'summary', 'theme']) || '').trim().slice(0, 120);
        if (sess.length) { entries.push({ date: dateKey, sessions: sess, focus: focus }); }
      });
    } else if (rawSched && typeof rawSched === 'object') {
      // Map form: { "2026-12-07": [1, 2], "2026-12-08": [3, 4, 5] }
      Object.keys(rawSched).sort().forEach(function (k, idx) {
        var mIso = k.match(/\d{4}-\d{2}-\d{2}/);
        var dateKey = (mIso && isValidDateKey(mIso[0])) ? mIso[0] : U.keyShift(startKey, idx);
        var val = rawSched[k];
        var sess = Array.isArray(val) || typeof val === 'string' || typeof val === 'number'
          ? toDays(val)
          : toDays(pick(val, ['sessions', 'days', 'lectures', 'items']));
        var focus = (val && typeof val === 'object' && !Array.isArray(val))
          ? String(pick(val, ['focus', 'note', 'label', 'title']) || '').trim().slice(0, 120)
          : '';
        if (sess.length) { entries.push({ date: dateKey, sessions: sess, focus: focus }); }
      });
    }
    return { entries: entries, startDate: startKey };
  }

  function parseReply(raw, m, fallbackStart) {
    var text = String(raw || '').replace(/[\u201C\u201D]/g, '"').replace(/[\u2018\u2019]/g, "'");
    var startFallback = isValidDateKey(fallbackStart) ? fallbackStart : U.todayKey();
    var res = {
      schedule: [],
      cover: [],
      skip: [],
      reason: '',
      suggested: null,
      startDate: startFallback,
      fromJson: false,
      isDateWise: false,
      ignored: 0,
      wrongModule: null
    };
    var found = null;

    jsonCandidates(text).forEach(function (c) {
      var o; try { o = JSON.parse(c); } catch (e) { return; }
      var candidate = extractPlanObject(o, m);
      if (candidate) { found = candidate; }
    });

    var seen = {}, rawSchedule = [], flatAll = [];
    if (found) {
      res.fromJson = true;
      var modField = pick(found, ['module', 'moduleId', 'module_id']);
      if (modField && String(modField).toUpperCase() !== String(m.id).toUpperCase()) {
        res.wrongModule = String(modField);
      }
      res.reason = String(pick(found, ['reason', 'summary', 'why', 'notes']) || '').trim().slice(0, 600);
      res.skip = toDays(pick(found, ['skip', 'skipped', 'exclude']) || []).filter(function (d) { return d >= m.startDay && d <= m.endDay; });
      var sp = parseInt(pick(found, ['suggestedPerDay', 'perDay', 'sessionsPerDay']), 10);
      if (sp >= 1 && sp <= 12) { res.suggested = sp; }

      var parsedSched = parseScheduleFromObject(found, m, startFallback);
      res.startDate = parsedSched.startDate;
      if (parsedSched.entries.length) {
        res.isDateWise = true;
        rawSchedule = parsedSched.entries;
      } else {
        flatAll = toDays(pick(found, ['cover', 'days', 'sessions', 'include', 'study']));
      }
    } else {
      // Fallback 1: lines containing YYYY-MM-DD and session numbers
      var lines = text.split(/\r?\n/);
      lines.forEach(function (line) {
        var dm = line.match(/(\d{4}-\d{2}-\d{2})/);
        if (!dm || !isValidDateKey(dm[1])) { return; }
        var rest = line.slice(line.indexOf(dm[1]) + 10);
        var nums = [];
        var reD = /\b(?:days?|d)\s*(\d+(?:\s*[-\u2013\u2014]\s*\d+)?)/gi, mt;
        while ((mt = reD.exec(rest))) { expand(mt[1], nums); }
        if (!nums.length) { expand(rest, nums); }
        var inRange = nums.filter(function (n) { return n >= m.startDay && n <= m.endDay; });
        if (inRange.length) { rawSchedule.push({ date: dm[1], sessions: inRange, focus: '' }); }
      });
      // Fallback 2: lines like "Day 1 - 1, 2, 4 sessions" or "Study Day 2: 5, 6, 7"
      if (!rawSchedule.length) {
        lines.forEach(function (line) {
          var sm = line.match(/^\s*(?:[-*•]\s*)?(?:study\s*)?day\s*(\d+)\s*(?:\([^)]*\))?\s*[:\-\u2013\u2014]+\s*(.+)$/i);
          if (!sm) { return; }
          var studyIdx = parseInt(sm[1], 10);
          if (!(studyIdx >= 1 && studyIdx <= 365)) { return; }
          var nums = [];
          expand(sm[2], nums);
          var inRange = nums.filter(function (n) { return n >= m.startDay && n <= m.endDay; });
          if (inRange.length) {
            rawSchedule.push({ date: U.keyShift(startFallback, studyIdx - 1), sessions: inRange, focus: '' });
          }
        });
      }
      if (rawSchedule.length) {
        res.isDateWise = true;
      } else {
        var re = /\bdays?\s*((?:\d+(?:\s*[-\u2013\u2014]\s*\d+)?(?:\s*(?:,|&|and)\s*)?)+)/gi, mt2;
        while ((mt2 = re.exec(text))) { expand(mt2[1], flatAll); }
        if (!flatAll.length && /^[\d\s,\u2013\u2014\-]+$/.test(text.trim())) { expand(text, flatAll); }
      }
    }

    if (rawSchedule.length) {
      var byDate = {}, order = [];
      rawSchedule.forEach(function (entry) {
        var clean = [];
        entry.sessions.forEach(function (d) {
          if (d < m.startDay || d > m.endDay) { res.ignored++; return; }
          if (!seen[d]) { seen[d] = true; clean.push(d); }
        });
        if (!clean.length) { return; }
        if (!byDate[entry.date]) { byDate[entry.date] = { date: entry.date, sessions: [], focus: entry.focus || '' }; order.push(entry.date); }
        clean.forEach(function (d) { byDate[entry.date].sessions.push(d); });
        if (entry.focus && !byDate[entry.date].focus) { byDate[entry.date].focus = entry.focus; }
      });
      res.schedule = order.sort().map(function (dk) { return byDate[dk]; });
      if (res.schedule.length) { res.startDate = res.schedule[0].date; }
      res.cover = scheduleDays(res.schedule);
    } else if (flatAll.length) {
      res.cover = flatAll.filter(function (d) {
        if (d < m.startDay || d > m.endDay) { res.ignored++; return false; }
        if (seen[d]) { return false; }
        seen[d] = true;
        return true;
      }).sort(function (a, b) { return a - b; });
      var per = res.suggested || 2;
      res.schedule = chunk(res.cover, per).map(function (g, i) {
        return { date: U.keyShift(res.startDate, i), sessions: g, focus: '' };
      });
    }
    return res;
  }

  // ---------- 3. one module editor ----------
  function moduleView(m) {
    var existing = plans[m.id] || null, total = m.endDay - m.startDay + 1;
    var doneCount = 0;
    for (var d0 = m.startDay; d0 <= m.endDay; d0++) { if (A.isDone(d0)) { doneCount++; } }

    var initSched = existing ? normalizeSchedule(existing, m) : [];
    var initStart = (initSched.length && initSched[0].date) || (existing && isValidDateKey(existing.startDate) ? existing.startDate : U.todayKey());

    var P = {
      sel: {},
      schedule: initSched.map(function (e) { return { date: e.date, sessions: e.sessions.slice(), focus: e.focus || '' }; }),
      start: initStart,
      reason: (existing && existing.reason) || '',
      skip: (existing && Array.isArray(existing.skip)) ? existing.skip.slice() : [],
      suggested: (existing && existing.suggestedPerDay) || null,
      shown: !!existing,
      splitPer: (existing && existing.perDay) || 2,
      sessionMeta: (existing && existing.sessionMeta && typeof existing.sessionMeta === 'object') ? Object.assign({}, existing.sessionMeta) : {}
    };
    scheduleDays(P.schedule).forEach(function (d) { P.sel[d] = true; });
    if (existing && Array.isArray(existing.days)) {
      existing.days.forEach(function (d) { if (d >= m.startDay && d <= m.endDay) { P.sel[d] = true; } });
    }

    function chosen() {
      var o = [];
      for (var d = m.startDay; d <= m.endDay; d++) { if (P.sel[d]) { o.push(d); } }
      return o;
    }
    function assignedMap() {
      var map = {};
      P.schedule.forEach(function (entry, idx) {
        entry.sessions.forEach(function (d) { map[d] = idx; });
      });
      return map;
    }
    function unassigned() {
      var am = assignedMap();
      return chosen().filter(function (d) { return am[d] === undefined; });
    }
    function removeFromSchedule(dayNum) {
      P.schedule.forEach(function (entry) {
        entry.sessions = entry.sessions.filter(function (x) { return x !== dayNum; });
      });
    }
    function sortSchedule() {
      P.schedule.sort(function (a, b) { return a.date < b.date ? -1 : (a.date > b.date ? 1 : 0); });
    }
    function nextAvailableDate() {
      if (!P.schedule.length) { return isValidDateKey(P.start) ? P.start : U.todayKey(); }
      var last = P.schedule[P.schedule.length - 1].date;
      return U.keyShift(last, 1);
    }

    var w = h('div', { class: 'pl' });
    w.appendChild(h('a', { class: 'pl-back', href: '#planner', text: '← All modules' }));
    w.appendChild(h('h2', { class: 'screen-h', text: U.shortModule(m) }));
    w.appendChild(h('p', { class: 'muted small', text: m.name + ' · ' + total + ' sessions (Day ' + m.startDay + '–' + m.endDay + ')' + (doneCount ? ' · ' + doneCount + ' done' : '') }));

    // ---- Step 1: Compact Prompt Builder ----
    var opt = {
      startDate: P.start,
      skipDone: doneCount > 0,
      task: false,
      practice: false,
      note: ''
    };
    var sizeBadge = h('p', { class: 'pl-size small', role: 'status' });
    var msg1 = h('p', { class: 'muted small', role: 'status' });
    var promptStartIn = h('input', { type: 'date', class: 'sel', 'aria-label': 'Plan start date' });
    promptStartIn.value = opt.startDate;
    var noteIn = h('input', {
      type: 'text',
      class: 'pl-input',
      placeholder: 'e.g. Finish in 6 days, lighter on Wed, 3–4 on Sat/Sun',
      'aria-label': 'Optional schedule preferences for AI'
    });
    var compactBtn = h('button', { type: 'button', class: 'pl-chip', text: 'Make compact', hidden: 'hidden' });

    function promptText() { return buildText(m, opt); }
    function updateSize() {
      var t = promptText(), n = t.length, tok = Math.round(n / 4);
      var status, cls = 'pl-size small';
      if (n > PROMPT_HIGH_CHARS) {
        status = 'Too long for some mobile paste boxes — turn off practice/tasks';
        cls += ' is-bad';
        compactBtn.hidden = false;
      } else if (n > PROMPT_WARN_CHARS) {
        status = 'Medium-long — still copyable, or tap Make compact';
        cls += ' is-warn';
        compactBtn.hidden = false;
      } else {
        status = 'Compact & safe to copy';
        cls += ' is-ok';
        compactBtn.hidden = true;
      }
      sizeBadge.className = cls;
      sizeBadge.textContent = U.num(n) + ' chars (~' + U.num(tok) + ' tokens) · ' + status;
      if (det.open) { prev.value = t; }
    }

    var taskCbEl = checkbox('Include short task summary (longer)', false, function (v) { opt.task = v; updateSize(); });
    var pracCbEl = checkbox('Include practice notes (much longer)', false, function (v) { opt.practice = v; updateSize(); });
    var skipDoneCbEl = doneCount > 0 ? checkbox('Exclude ' + doneCount + ' already-done session' + (doneCount === 1 ? '' : 's') + ' (shorter)', true, function (v) { opt.skipDone = v; updateSize(); }) : null;

    compactBtn.addEventListener('click', function () {
      opt.task = false; opt.practice = false;
      if (doneCount > 0) { opt.skipDone = true; }
      var tIn = taskCbEl.querySelector('input'); if (tIn) { tIn.checked = false; }
      var pIn = pracCbEl.querySelector('input'); if (pIn) { pIn.checked = false; }
      if (skipDoneCbEl) { var sIn = skipDoneCbEl.querySelector('input'); if (sIn) { sIn.checked = true; } }
      updateSize();
    });

    promptStartIn.addEventListener('change', function () {
      if (isValidDateKey(promptStartIn.value)) {
        opt.startDate = promptStartIn.value;
        P.start = promptStartIn.value;
        shiftStartIn.value = P.start;
        updateSize();
      }
    });
    noteIn.addEventListener('input', function () { opt.note = noteIn.value; updateSize(); });

    var prev = h('textarea', { class: 'notes', rows: 8, readonly: 'readonly', 'aria-label': 'Prompt text that will be copied' });
    var det = h('details', { class: 'pl-det' }, h('summary', { text: 'Preview prompt text' }), prev);
    det.addEventListener('toggle', function () { if (det.open) { prev.value = promptText(); } });

    var copyBtn = h('button', { type: 'button', class: 'btn primary', text: 'Copy prompt for AI', onclick: function () {
      var t = promptText();
      copyText(t).then(function (ok) {
        msg1.className = ok ? 'muted small' : 'err small';
        msg1.textContent = ok
          ? 'Copied (' + U.num(t.length) + ' chars). Paste into ChatGPT to get your date-wise JSON schedule.'
          : 'Copy was blocked. Tap “Preview prompt text”, select all and copy manually.';
        if (!ok) { det.open = true; prev.value = t; }
      });
    } });

    w.appendChild(h('section', { class: 'card' },
      h('h3', { text: '1 · Copy compact prompt for ChatGPT' }),
      h('p', { class: 'muted small', text: 'Uses a compact 1-line-per-session format so large modules stay under character limits and asks AI for a date-wise schedule (varying sessions per day).' }),
      h('label', { class: 'pl-date' }, h('span', { class: 'set-label', text: 'Start date for schedule' }), promptStartIn),
      h('label', { class: 'pl-date' }, h('span', { class: 'set-label', text: 'Your pace / constraints (optional)' }), noteIn),
      skipDoneCbEl,
      taskCbEl,
      pracCbEl,
      h('div', { class: 'pl-size-row' }, sizeBadge, compactBtn),
      h('div', { class: 'btnrow' }, copyBtn, h('a', { class: 'btn ghost', href: 'https://chatgpt.com/', target: '_blank', rel: 'noopener', text: 'Open ChatGPT' })),
      msg1, det));
    updateSize();

    // ---- Step 2: Paste ChatGPT reply OR Import JSON file ----
    var ta = h('textarea', { class: 'notes', rows: 6, placeholder: 'Paste ChatGPT’s reply or JSON here…', 'aria-label': 'ChatGPT reply or JSON' });
    var msg2 = h('div', { class: 'pl-msg', role: 'status' });
    var listBox = h('div', { class: 'pl-list-box' });

    function say(t, bad) {
      msg2.replaceChildren();
      if (t) { msg2.appendChild(h('p', { class: bad ? 'err small' : 'muted small', text: t })); }
    }

    function applyParsed(rawText, sourceLabel) {
      if (!String(rawText || '').trim()) { say('Paste ChatGPT’s reply or pick a .json file first.', true); return; }
      var r = parseReply(rawText, m, P.start);
      if (!r.cover.length) {
        var extra = r.wrongModule ? ' (The JSON appears to be for module ' + r.wrongModule + ', not ' + m.id + '.)' : '';
        say('Could not find any Day numbers for ' + m.id + ' (Days ' + m.startDay + '–' + m.endDay + ') in that ' + sourceLabel + '.' + extra, true);
        return;
      }
      P.sel = {}; r.cover.forEach(function (d) { P.sel[d] = true; });
      P.schedule = r.schedule.map(function (e) { return { date: e.date, sessions: e.sessions.slice(), focus: e.focus || '' }; });
      P.start = r.startDate || (P.schedule[0] && P.schedule[0].date) || P.start;
      P.reason = r.reason;
      P.skip = r.skip;
      P.suggested = r.suggested;
      P.shown = true;
      promptStartIn.value = P.start;
      shiftStartIn.value = P.start;
      opt.startDate = P.start;
      updateSize();

      var counts = P.schedule.map(function (e) { return e.sessions.length; }).join(', ');
      var note;
      if (r.fromJson && r.isDateWise) {
        note = 'Loaded ' + r.cover.length + ' sessions across ' + P.schedule.length + ' dates (' + counts + ' per date) from ' + sourceLabel + '.';
      } else if (r.fromJson) {
        note = 'Loaded ' + r.cover.length + ' sessions from JSON and mapped them across ' + P.schedule.length + ' dates. Adjust any date below.';
      } else if (r.isDateWise) {
        note = 'Picked up ' + r.cover.length + ' sessions across ' + P.schedule.length + ' dates from text. Check each date below.';
      } else {
        note = 'No JSON block found; picked up ' + r.cover.length + ' Day numbers from text. Check the schedule below carefully.';
      }
      if (r.ignored) { note += ' ' + r.ignored + ' out-of-module number' + (r.ignored === 1 ? ' was' : 's were') + ' ignored.'; }
      say(note, !r.fromJson);
      paintAll();
    }

    var pasteBtn = h('button', { type: 'button', class: 'btn ghost', text: 'Paste', onclick: function () {
      if (navigator.clipboard && navigator.clipboard.readText) {
        navigator.clipboard.readText().then(function (t) { ta.value = t; applyParsed(t, 'pasted reply'); },
          function () { say('Paste was blocked. Touch and hold in the box and choose Paste.', true); });
      } else { say('Touch and hold in the box and choose Paste.', true); }
    } });

    var jsonFileIn = h('input', { type: 'file', accept: '.json,application/json,text/plain', hidden: 'hidden' });
    jsonFileIn.addEventListener('change', function () {
      var file = jsonFileIn.files && jsonFileIn.files[0];
      jsonFileIn.value = '';
      if (!file) { return; }
      var reader = new FileReader();
      reader.onload = function () {
        var content = String(reader.result || '');
        ta.value = content;
        applyParsed(content, file.name);
      };
      reader.onerror = function () { say('Could not read that file.', true); };
      reader.readAsText(file);
    });
    var importFileBtn = h('label', { class: 'btn ghost pl-file-btn' }, 'Import .json file', jsonFileIn);

    var allBtn = h('button', { type: 'button', class: 'btn ghost', text: 'Plan all remaining manually', onclick: function () {
      P.sel = {};
      var rem = [];
      for (var d = m.startDay; d <= m.endDay; d++) { if (!A.isDone(d)) { P.sel[d] = true; rem.push(d); } }
      if (!rem.length) {
        for (d = m.startDay; d <= m.endDay; d++) { P.sel[d] = true; rem.push(d); }
      }
      var per = Math.max(1, Math.min(P.splitPer || 2, rem.length));
      var base = isValidDateKey(P.start) ? P.start : U.todayKey();
      P.schedule = chunk(rem, per).map(function (g, idx) { return { date: U.keyShift(base, idx), sessions: g, focus: '' }; });
      P.reason = ''; P.suggested = null; P.shown = true;
      say('Loaded ' + rem.length + ' sessions. Edit dates and sessions per day below.');
      paintAll();
    } });

    w.appendChild(h('section', { class: 'card' },
      h('h3', { text: '2 · Paste ChatGPT reply or import JSON' }),
      h('p', { class: 'muted small', text: 'Paste ChatGPT’s full reply below, or import a .json file it generated. Both date-wise schedules and legacy JSON work.' }),
      ta,
      h('div', { class: 'btnrow' },
        h('button', { type: 'button', class: 'btn primary', text: 'Read reply', onclick: function () { applyParsed(ta.value, 'reply'); } }),
        pasteBtn,
        importFileBtn,
        allBtn),
      msg2, listBox));

    // ---- Step 3: Interactive Date-Wise Schedule Builder ----
    var summaryEl = h('p', { class: 'pl-sched-summary' });
    var distEl = h('div', { class: 'pl-dist' });
    var shiftStartIn = h('input', { type: 'date', class: 'sel', 'aria-label': 'Shift schedule start date' });
    shiftStartIn.value = P.start;
    var schedHost = h('div', { class: 'pl-day-list' });
    var unassignedHost = h('div', { class: 'pl-unassigned' });
    var saveMsg = h('p', { class: 'muted small', role: 'status' });
    var saveBtn = h('button', { type: 'button', class: 'btn primary', text: existing ? 'Update saved plan' : 'Save date-wise plan' });
    var exportBtn = h('button', { type: 'button', class: 'btn ghost', text: 'Export .json' });

    function buildSavePayload() {
      sortSchedule();
      var nonEmpty = P.schedule
        .filter(function (e) { return isValidDateKey(e.date) && e.sessions.length > 0; })
        .map(function (e) {
          return { date: e.date, sessions: e.sessions.slice(), focus: (e.focus || '').trim().slice(0, 120) };
        });
      var flatDays = scheduleDays(nonEmpty);
      var avgPer = nonEmpty.length ? Math.max(1, Math.round(flatDays.length / nonEmpty.length)) : 1;
      var now = new Date().toISOString();
      var nextMeta = {};
      var dateOfDay = {};
      nonEmpty.forEach(function (e) { e.sessions.forEach(function (dNum) { dateOfDay[String(dNum)] = e.date; }); });
      Object.keys(P.sessionMeta || {}).forEach(function (dk) {
        if (!dateOfDay[dk]) { return; }
        var prevM = Object.assign({}, P.sessionMeta[dk]);
        if (prevM.scheduledDate && prevM.scheduledDate !== dateOfDay[dk]) {
          prevM.scheduledDate = dateOfDay[dk];
          prevM.missed = false;
          prevM.missedAt = null;
        }
        nextMeta[dk] = prevM;
      });
      return {
        moduleId: m.id,
        version: 2,
        mode: 'datewise',
        startDate: nonEmpty.length ? nonEmpty[0].date : (P.start || U.todayKey()),
        days: flatDays,
        skip: P.skip || [],
        schedule: nonEmpty,
        perDay: avgPer,
        suggestedPerDay: P.suggested || avgPer,
        reason: P.reason || '',
        sessionMeta: nextMeta,
        savedAt: (existing && existing.savedAt) || now,
        updatedAt: now
      };
    }

    shiftStartIn.addEventListener('change', function () {
      if (!isValidDateKey(shiftStartIn.value)) { return; }
      var newStart = shiftStartIn.value;
      if (P.schedule.length) {
        sortSchedule();
        var delta = dateDiffDays(P.schedule[0].date, newStart);
        if (delta !== 0) {
          P.schedule.forEach(function (e) { e.date = U.keyShift(e.date, delta); });
        }
      }
      P.start = newStart;
      promptStartIn.value = newStart;
      opt.startDate = newStart;
      updateSize();
      paintPlan();
    });

    var addDateBtn = h('button', { type: 'button', class: 'pl-chip', text: '+ Add date', onclick: function () {
      sortSchedule();
      P.schedule.push({ date: nextAvailableDate(), sessions: [], focus: '' });
      paintPlan();
    } });

    var splitSel = h('select', { class: 'sel pl-split-sel', 'aria-label': 'Quick redistribute sessions per day' });
    [1, 2, 3, 4, 5, 6].forEach(function (k) {
      var o = h('option', { value: String(k), text: k + '/day' });
      if (k === P.splitPer) { o.selected = true; }
      splitSel.appendChild(o);
    });
    splitSel.addEventListener('change', function () { P.splitPer = parseInt(splitSel.value, 10) || 2; });
    var evenBtn = h('button', { type: 'button', class: 'pl-chip', text: 'Auto-split', onclick: function () {
      var all = chosen();
      if (!all.length) { return; }
      var base = isValidDateKey(P.start) ? P.start : U.todayKey();
      var per = Math.max(1, parseInt(splitSel.value, 10) || 2);
      P.schedule = chunk(all, per).map(function (g, i) { return { date: U.keyShift(base, i), sessions: g, focus: '' }; });
      paintPlan();
    } });

    saveBtn.addEventListener('click', function () {
      var unass = unassigned();
      if (unass.length) {
        // Place any leftover selected sessions onto a date if user forgot, or confirm
        var targetDate = nextAvailableDate();
        P.schedule.push({ date: targetDate, sessions: unass.slice(), focus: '' });
      }
      var rec = buildSavePayload();
      if (!rec.days.length) {
        saveMsg.className = 'err small';
        saveMsg.textContent = 'Add at least one session to a date before saving.';
        return;
      }
      savePlan(rec).then(function () {
        existing = plans[m.id];
        P.schedule = rec.schedule.map(function (e) { return { date: e.date, sessions: e.sessions.slice(), focus: e.focus }; });
        saveBtn.textContent = 'Update saved plan';
        paintPlan();
        saveMsg.className = 'muted small';
        saveMsg.replaceChildren(
          'Saved (' + rec.days.length + ' sessions across ' + rec.schedule.length + ' dates) & queued for Luma ✓  ',
          h('a', { href: '#plans', text: 'See my plans' })
        );
      }, function (e) {
        saveMsg.className = 'err small';
        saveMsg.textContent = 'Could not save: ' + ((e && e.message) || e);
      });
    });

    exportBtn.addEventListener('click', function () {
      var rec = buildSavePayload();
      if (!rec.schedule.length) { return; }
      var out = {
        module: m.id,
        startDate: rec.startDate,
        schedule: rec.schedule,
        skip: rec.skip,
        reason: rec.reason
      };
      downloadJson('bytewise-plan-' + m.id.toLowerCase() + '-' + rec.startDate + '.json', out).catch(function () {});
    });

    var step3 = h('section', { class: 'card', hidden: 'hidden' },
      h('h3', { text: '3 · Date-wise schedule' }),
      h('p', { class: 'muted small', text: 'Assign exact sessions to each date. Move sessions between dates, edit dates, or add new dates.' }),
      summaryEl,
      distEl,
      h('div', { class: 'pl-sched-bar' },
        h('label', { class: 'pl-shift-label' }, h('span', { class: 'muted small', text: 'Shift from' }), shiftStartIn),
        addDateBtn,
        h('div', { class: 'pl-split-group' }, splitSel, evenBtn)),
      schedHost,
      unassignedHost,
      h('div', { class: 'btnrow' }, saveBtn, exportBtn),
      saveMsg);
    w.appendChild(step3);

    function paintPlan() {
      var days = chosen();
      step3.hidden = !days.length && !P.schedule.length;
      if (step3.hidden) { return; }

      sortSchedule();
      var activeDates = P.schedule.filter(function (e) { return e.sessions.length > 0; });
      var plannedCount = scheduleDays(activeDates).length;
      var span = activeDates.length
        ? (formatDateShort(activeDates[0].date) + (activeDates.length > 1 ? ' → ' + formatDateShort(activeDates[activeDates.length - 1].date) : ''))
        : 'No dates scheduled yet';

      summaryEl.textContent = plannedCount + ' session' + (plannedCount === 1 ? '' : 's') + ' across ' +
        activeDates.length + ' date' + (activeDates.length === 1 ? '' : 's') + ' · ' + span;

      distEl.replaceChildren();
      activeDates.forEach(function (e) {
        distEl.appendChild(h('span', { class: 'pl-dist-pill', text: formatDateShort(e.date) + ': ' + e.sessions.length }));
      });

      schedHost.replaceChildren();
      var unass = unassigned();

      P.schedule.forEach(function (entry, idx) {
        var dateIn = h('input', { type: 'date', class: 'sel pl-card-date', 'aria-label': 'Scheduled date' });
        dateIn.value = entry.date;
        dateIn.addEventListener('change', function () {
          if (!isValidDateKey(dateIn.value)) { return; }
          var target = dateIn.value;
          // If another slot already has this date, merge into it
          var dupIdx = -1;
          for (var j = 0; j < P.schedule.length; j++) {
            if (j !== idx && P.schedule[j].date === target) { dupIdx = j; break; }
          }
          if (dupIdx !== -1) {
            entry.sessions.forEach(function (d) {
              if (P.schedule[dupIdx].sessions.indexOf(d) === -1) { P.schedule[dupIdx].sessions.push(d); }
            });
            if (entry.focus && !P.schedule[dupIdx].focus) { P.schedule[dupIdx].focus = entry.focus; }
            P.schedule.splice(idx, 1);
          } else {
            entry.date = target;
          }
          sortSchedule();
          if (P.schedule.length) {
            P.start = P.schedule[0].date;
            shiftStartIn.value = P.start;
            promptStartIn.value = P.start;
            opt.startDate = P.start;
            updateSize();
          }
          paintPlan();
        });

        var focusIn = h('input', {
          type: 'text',
          class: 'pl-focus-in',
          value: entry.focus || '',
          placeholder: 'Focus note for this date (optional)',
          'aria-label': 'Focus note for ' + entry.date
        });
        focusIn.addEventListener('input', function () { entry.focus = focusIn.value; });

        var rmDayBtn = h('button', {
          type: 'button',
          class: 'pl-mini-btn danger',
          title: 'Remove date',
          'aria-label': 'Remove date ' + entry.date,
          text: '✕',
          onclick: function () { P.schedule.splice(idx, 1); paintPlan(); }
        });

        var countTag = h('span', { class: 'pl-day-badge', text: entry.sessions.length + (entry.sessions.length === 1 ? ' session' : ' sessions') });

        var card = h('div', { class: 'pl-day-card' + (entry.date === U.todayKey() ? ' is-today' : '') },
          h('div', { class: 'pl-day-head' },
            h('div', { class: 'pl-day-title' },
              h('strong', { text: 'Day ' + (idx + 1) + ' · ' + formatDateRelative(entry.date) }),
              countTag),
            h('div', { class: 'pl-day-controls' }, dateIn, rmDayBtn)),
          focusIn);

        var sessList = h('div', { class: 'pl-day-sessions' });
        if (!entry.sessions.length) {
          sessList.appendChild(h('p', { class: 'muted small pl-empty-day', text: 'No sessions on this date yet.' }));
        }
        entry.sessions.forEach(function (dNum) {
          var s = C.session(dNum), done = A.isDone(dNum);
          var upBtn = h('button', {
            type: 'button', class: 'pl-mini-btn', 'aria-label': 'Move Day ' + dNum + ' to previous date',
            title: 'Move to previous date', disabled: idx === 0 ? 'disabled' : null, text: '↑',
            onclick: function () {
              entry.sessions = entry.sessions.filter(function (x) { return x !== dNum; });
              P.schedule[idx - 1].sessions.push(dNum);
              paintPlan();
            }
          });
          var dnBtn = h('button', {
            type: 'button', class: 'pl-mini-btn', 'aria-label': 'Move Day ' + dNum + ' to next date',
            title: 'Move to next date', text: '↓',
            onclick: function () {
              entry.sessions = entry.sessions.filter(function (x) { return x !== dNum; });
              if (idx + 1 >= P.schedule.length) {
                P.schedule.push({ date: U.keyShift(entry.date, 1), sessions: [dNum], focus: '' });
              } else {
                P.schedule[idx + 1].sessions.unshift(dNum);
              }
              paintPlan();
            }
          });
          var rmBtn = h('button', {
            type: 'button', class: 'pl-mini-btn', 'aria-label': 'Unassign Day ' + dNum,
            title: 'Remove from this date', text: '−',
            onclick: function () {
              entry.sessions = entry.sessions.filter(function (x) { return x !== dNum; });
              paintPlan();
            }
          });
          var metaBadge = renderSlotAndMissed({ moduleId: m.id, sessionMeta: P.sessionMeta }, dNum, false);
          sessList.appendChild(h('div', { class: 'pl-sess-item' + (done ? ' is-done' : '') },
            h('div', { class: 'pl-sess-info' },
              h('strong', { text: 'Day ' + dNum + ' · ' + title(dNum) }),
              h('span', { class: 'muted small', text: (s && s.topic ? s.topic : '') + (s && s.time ? ' · ' + s.time : '') + (done ? ' · ✓ Done' : '') }),
              metaBadge),
            h('div', { class: 'pl-sess-acts' }, upBtn, dnBtn, rmBtn)));
        });
        card.appendChild(sessList);

        // Quick-add unassigned session directly to this date
        if (unass.length) {
          var addSel = h('select', { class: 'sel pl-add-sel', 'aria-label': 'Add session to ' + entry.date },
            h('option', { value: '', text: '+ Add session to this date…' }));
          unass.forEach(function (ud) {
            addSel.appendChild(h('option', { value: String(ud), text: 'Day ' + ud + ' — ' + shortText(title(ud), 44) }));
          });
          addSel.addEventListener('change', function () {
            var val = parseInt(addSel.value, 10);
            if (!val) { return; }
            entry.sessions.push(val);
            paintPlan();
          });
          card.appendChild(addSel);
        }

        schedHost.appendChild(card);
      });

      // Unassigned sessions tray
      unassignedHost.replaceChildren();
      if (unass.length) {
        var tray = h('div', { class: 'pl-unass-box' },
          h('div', { class: 'pl-unass-head' },
            h('strong', { text: 'Unassigned sessions (' + unass.length + ')' }),
            h('button', { type: 'button', class: 'pl-chip', text: 'Place on next date', onclick: function () {
              sortSchedule();
              P.schedule.push({ date: nextAvailableDate(), sessions: unass.slice(), focus: '' });
              paintPlan();
            } })),
          h('p', { class: 'muted small', text: 'Pick these from any date card above, or tap “Place on next date”.' }),
          h('div', { class: 'pl-unass-chips' }, unass.map(function (ud) {
            return h('span', { class: 'pl-unass-chip', text: 'Day ' + ud + ' · ' + shortText(title(ud), 28) });
          })));
        unassignedHost.appendChild(tray);
      }

      saveMsg.replaceChildren();
    }

    function paintList() {
      listBox.replaceChildren();
      if (!P.shown) { return; }
      var count = h('p', { class: 'pl-count', role: 'status' });
      function paintCount() { count.textContent = 'Selected ' + chosen().length + ' of ' + total + ' sessions'; }
      var tools = h('div', { class: 'pl-tools' },
        h('button', { type: 'button', class: 'pl-chip', text: 'All', onclick: function () {
          for (var d = m.startDay; d <= m.endDay; d++) { P.sel[d] = true; }
          paintAll();
        } }),
        h('button', { type: 'button', class: 'pl-chip', text: 'None', onclick: function () {
          P.sel = {}; P.schedule = []; paintAll();
        } }),
        h('button', { type: 'button', class: 'pl-chip', text: 'Not done only', onclick: function () {
          P.sel = {};
          for (var d = m.startDay; d <= m.endDay; d++) { if (!A.isDone(d)) { P.sel[d] = true; } else { removeFromSchedule(d); } }
          paintAll();
        } }));
      var list = h('div', { class: 'pl-list', role: 'list' });
      function row(d) {
        var s = C.session(d), cb = h('input', { type: 'checkbox' }); cb.checked = !!P.sel[d];
        var r = h('label', { class: 'pl-row' + (cb.checked ? ' is-on' : ''), role: 'listitem' }, cb,
          h('span', { class: 'pl-row-main' },
            h('strong', { text: title(d) }),
            h('span', { class: 'muted small', text: 'Day ' + d + (s && s.time ? ' · ' + s.time : '') + (A.isDone(d) ? ' · done' : '') })));
        cb.addEventListener('change', function () {
          if (cb.checked) {
            P.sel[d] = true;
            // Automatically place into last date if a schedule exists and it isn't placed yet
            if (P.schedule.length && assignedMap()[d] === undefined) {
              P.schedule[P.schedule.length - 1].sessions.push(d);
            } else if (!P.schedule.length) {
              P.schedule.push({ date: isValidDateKey(P.start) ? P.start : U.todayKey(), sessions: [d], focus: '' });
            }
          } else {
            delete P.sel[d];
            removeFromSchedule(d);
          }
          r.classList.toggle('is-on', cb.checked);
          paintCount(); paintPlan();
        });
        return r;
      }
      for (var d = m.startDay; d <= m.endDay; d++) { list.appendChild(row(d)); }

      var detList = h('details', { class: 'pl-det' },
        h('summary', { text: 'Edit included sessions (' + chosen().length + '/' + total + ')' }),
        tools, list);
      if (!P.schedule.length) { detList.open = true; }

      if (P.reason) { listBox.appendChild(h('p', { class: 'pl-reason' }, h('strong', { text: 'AI note: ' }), P.reason)); }
      listBox.appendChild(count);
      listBox.appendChild(detList);
      paintCount();
    }

    function paintAll() { paintList(); paintPlan(); }
    paintAll();
    return w;
  }

  // ---------- 4. My Plans screen (Today's planned lectures + date-wise plan cards) ----------
  function collectAllPlannedByDate(savedPlans) {
    var byDate = {};
    savedPlans.forEach(function (p) {
      var m = C.module(p.moduleId); if (!m) { return; }
      var sched = normalizeSchedule(p, m);
      sched.forEach(function (entry) {
        entry.sessions.forEach(function (dNum) {
          if (!byDate[entry.date]) { byDate[entry.date] = []; }
          byDate[entry.date].push({ module: m, plan: p, day: dNum, focus: entry.focus || '', meta: sessionMetaOf(p, dNum) });
        });
      });
    });
    return byDate;
  }

  function todayAgendaSection(savedPlans) {
    var byDate = collectAllPlannedByDate(savedPlans);
    var today = U.todayKey();
    var dates = Object.keys(byDate).sort();
    var upcomingDates = dates.filter(function (dk) { return dk >= today; }).slice(0, 4);
    var overdueItems = [];
    var missedItems = [];
    dates.forEach(function (dk) {
      byDate[dk].forEach(function (it) {
        if (isSessionMissed(it.plan, it.day)) {
          missedItems.push(Object.assign({ date: dk }, it));
        } else if (dk < today && !A.isDone(it.day) && A.status(it.day) !== 'skipped') {
          overdueItems.push(Object.assign({ date: dk }, it));
        }
      });
    });

    if (!upcomingDates.length && !overdueItems.length && !missedItems.length) { return null; }

    var box = h('section', { class: 'card pl-agenda-card' },
      h('h3', { text: 'Planned lectures' }));

    if (missedItems.length) {
      box.appendChild(h('p', { class: 'pl-sub pl-missed-heading', text: 'Missed in Luma (' + missedItems.length + ') — tap to reschedule' }));
      missedItems.forEach(function (it) {
        var cardRow = h('div', { class: 'pl-next is-missed' },
          h('a', { class: 'pl-next-link', href: '#today/' + it.day },
            h('strong', { text: title(it.day) }),
            h('span', { class: 'muted small', text: formatDateShort(it.date) + ' · ' + U.shortModule(it.module) + ' · Day ' + it.day })),
          renderSlotAndMissed(it.plan, it.day, true));
        box.appendChild(cardRow);
      });
    }

    if (byDate[today] && byDate[today].length) {
      var tDone = byDate[today].filter(function (x) { return A.isDone(x.day); }).length;
      box.appendChild(h('p', { class: 'pl-sub', text: 'Today · ' + formatDateShort(today) + ' (' + tDone + '/' + byDate[today].length + ' done)' }));
      byDate[today].forEach(function (it) {
        var done = A.isDone(it.day), s = C.session(it.day), missed = isSessionMissed(it.plan, it.day);
        var metaRow = renderSlotAndMissed(it.plan, it.day, true);
        box.appendChild(h('div', { class: 'pl-next' + (done ? ' is-done' : '') + (missed ? ' is-missed' : '') },
          h('a', { class: 'pl-next-link', href: '#today/' + it.day },
            h('strong', { text: (done ? '✓ ' : '') + title(it.day) }),
            h('span', { class: 'muted small', text: U.shortModule(it.module) + ' · Day ' + it.day + (s && s.time ? ' · ' + s.time : '') })),
          metaRow));
      });
    } else {
      box.appendChild(h('p', { class: 'muted small', text: 'No lectures scheduled for today (' + formatDateShort(today) + ').' }));
    }

    var futureOnly = upcomingDates.filter(function (dk) { return dk > today; });
    if (futureOnly.length) {
      box.appendChild(h('p', { class: 'pl-sub', text: 'Coming up next' }));
      futureOnly.forEach(function (dk) {
        var list = byDate[dk];
        box.appendChild(h('div', { class: 'pl-up-row' },
          h('strong', { class: 'small', text: formatDateRelative(dk) + ' · ' + list.length + ' lecture' + (list.length === 1 ? '' : 's') }),
          h('span', { class: 'muted small', text: list.map(function (x) {
            var sl = formatLumaSlot(x.meta);
            return 'Day ' + x.day + ' (' + shortText(title(x.day), 30) + (sl ? ' · ' + sl : '') + ')';
          }).join(' · ') })));
      });
    }

    if (overdueItems.length) {
      box.appendChild(h('details', { class: 'pl-det' },
        h('summary', { text: 'Carryover from earlier dates (' + overdueItems.length + ')' }),
        overdueItems.slice(0, 12).map(function (it) {
          return h('div', { class: 'pl-next' },
            h('a', { class: 'pl-next-link', href: '#today/' + it.day },
              h('strong', { text: title(it.day) }),
              h('span', { class: 'muted small', text: formatDateShort(it.date) + ' · ' + U.shortModule(it.module) + ' · Day ' + it.day })),
            renderSlotAndMissed(it.plan, it.day, true));
        })));
    }
    return box;
  }

  function planCard(p) {
    var m = C.module(p.moduleId); if (!m) { return null; }
    var sched = normalizeSchedule(p, m);
    var days = scheduleDays(sched);
    var n = days.length;
    var done = days.filter(function (d) { return A.isDone(d); }).length;
    var pct = U.pct(done, n);
    var today = U.todayKey();
    var span = sched.length
      ? (formatDateShort(sched[0].date) + (sched.length > 1 ? ' → ' + formatDateShort(sched[sched.length - 1].date) : ''))
      : '';
    var counts = sched.map(function (e) { return e.sessions.length; });
    var minC = counts.length ? Math.min.apply(null, counts) : 0;
    var maxC = counts.length ? Math.max.apply(null, counts) : 0;
    var paceText = minC === maxC ? (minC + '/day') : (minC + '–' + maxC + '/day');

    var card = h('section', { class: 'card plan-card' },
      h('h3', { text: U.shortModule(m) }),
      h('p', { class: 'muted small', text: n + ' sessions · ' + sched.length + ' date' + (sched.length === 1 ? '' : 's') + ' (' + paceText + ')' + (span ? ' · ' + span : '') }),
      U.bar(pct),
      h('p', { class: 'small', text: done + ' of ' + n + ' done (' + pct + '%)' }));

    // Highlight today's slot or next date with pending sessions
    var focusEntry = null;
    for (var i = 0; i < sched.length; i++) {
      if (sched[i].date === today) { focusEntry = sched[i]; break; }
    }
    if (!focusEntry) {
      for (i = 0; i < sched.length; i++) {
        if (pending(sched[i].sessions).length) { focusEntry = sched[i]; break; }
      }
    }

    if (focusEntry && pending(days).length) {
      card.appendChild(h('p', { class: 'pl-sub', text: formatDateRelative(focusEntry.date) + ' (' + focusEntry.sessions.length + ' planned)' + (focusEntry.focus ? ' — ' + focusEntry.focus : '') }));
      focusEntry.sessions.forEach(function (d) {
        var isD = A.isDone(d), missed = isSessionMissed(p, d);
        card.appendChild(h('div', { class: 'pl-next' + (isD ? ' is-done' : '') + (missed ? ' is-missed' : '') },
          h('a', { class: 'pl-next-link', href: '#today/' + d },
            h('strong', { text: (isD ? '✓ ' : '') + title(d) }),
            h('span', { class: 'muted small', text: 'Day ' + d + (isD ? ' · Completed' : ' · Open session') })),
          renderSlotAndMissed(p, d, true)));
      });
    } else if (!pending(days).length) {
      card.appendChild(h('p', { class: 'done-line', text: 'Every session in this plan is finished.' }));
    }

    // Expandable full date-wise schedule
    card.appendChild(h('details', { class: 'pl-det' },
      h('summary', { text: 'Full date-wise schedule (' + sched.length + ' dates)' }),
      sched.map(function (entry, idx) {
        var dDone = entry.sessions.filter(function (d) { return A.isDone(d); }).length;
        return h('div', { class: 'pl-day' + (entry.date === today ? ' is-today' : '') },
          h('strong', { text: 'Day ' + (idx + 1) + ' · ' + formatDateRelative(entry.date) + ' (' + dDone + '/' + entry.sessions.length + ')' }),
          entry.focus ? h('span', { class: 'muted small', text: entry.focus }) : null,
          entry.sessions.map(function (d) {
            var isD = A.isDone(d), sl = formatLumaSlot(sessionMetaOf(p, d)), missed = isSessionMissed(p, d);
            return h('div', { class: 'pl-day-row' },
              h('a', { class: 'pl-day-link small' + (isD ? ' is-done' : ''), href: '#today/' + d, text: (isD ? '✓ ' : '• ') + 'Day ' + d + ' — ' + title(d) + (sl ? ' · ◷ ' + sl : '') }),
              missed ? renderSlotAndMissed(p, d, true) : null);
          }));
      })));

    if (p.reason) { card.appendChild(h('p', { class: 'muted small pl-card-reason', text: 'AI: ' + p.reason })); }
    card.appendChild(h('div', { class: 'btnrow' },
      h('a', { class: 'btn ghost', href: '#planner/' + p.moduleId, text: 'Edit schedule' }),
      h('button', { type: 'button', class: 'btn ghost', text: 'Delete', onclick: function () {
        if (confirm('Delete the saved plan for ' + m.name + '? Your session progress is not touched.')) {
          deletePlan(p.moduleId).then(function () { render(true); });
        }
      } })));
    return card;
  }

  function listView() {
    var w = h('div', { class: 'pl' });
    w.appendChild(h('h2', { class: 'screen-h', text: 'Date-wise Planner' }));
    w.appendChild(h('ol', { class: 'pl-steps' },
      h('li', { text: 'Pick a module, choose a start date, and copy the compact prompt.' }),
      h('li', { text: 'ChatGPT returns a date-wise schedule JSON (varying sessions per day).' }),
      h('li', { text: 'Paste the reply or import the .json file here.' }),
      h('li', { text: 'Tweak any date or session and save — it syncs straight to Luma.' })));
    w.appendChild(h('a', { class: 'btn ghost pl-new', href: '#plans', text: 'See my saved plans' }));
    w.appendChild(h('h3', { class: 'ph', text: 'Choose a module' }));
    C.modules.forEach(function (m) {
      var st = A.topicStats(m), saved = plans[m.id];
      var badge = null;
      if (saved) {
        var sc = normalizeSchedule(saved, m);
        badge = h('span', { class: 'pl-badge', text: sc.length + 'd plan' });
      }
      w.appendChild(h('a', { class: 'pl-mod', href: '#planner/' + m.id },
        h('span', { class: 'pl-mod-main' },
          h('strong', { text: U.shortModule(m) }),
          h('span', { class: 'muted small', text: st.total + ' sessions · ' + st.done + ' done' })),
        badge || h('span', { class: 'pc-go', 'aria-hidden': 'true', text: '›' })));
    });
    return w;
  }

  function plansView() {
    var w = h('div', { class: 'pl' });
    w.appendChild(h('h2', { class: 'screen-h', text: 'My plans' }));
    w.appendChild(h('a', { class: 'btn primary pl-new', href: '#planner', text: '+ New date-wise plan' }));
    var saved = C.modules.map(function (m) { return plans[m.id]; }).filter(Boolean);
    if (!saved.length) {
      w.appendChild(h('p', { class: 'muted', text: 'No saved plans yet. Tap the button above to build a date-wise schedule with ChatGPT or manually.' }));
    } else {
      var agenda = todayAgendaSection(saved);
      if (agenda) { w.appendChild(agenda); }
      saved.forEach(function (p) { var c = planCard(p); if (c) { w.appendChild(c); } });
    }
    return w;
  }

  function render(keepScroll) {
    if (U.route('plans') !== null) {
      plansRoot.replaceChildren(plansView());
      if (keepScroll !== true) { var mm = document.getElementById('main'); if (mm) { mm.scrollTop = 0; } }
      return;
    }
    var r = U.route('planner'); if (r === null) { return; }
    var m = r[0] ? C.module(r[0]) : null;
    root.replaceChildren(m ? moduleView(m) : listView());
    if (keepScroll !== true) { var main = document.getElementById('main'); if (main) { main.scrollTop = 0; } }
  }

  function onData() {
    var r = U.route('planner');
    if ((r !== null && !r[0]) || U.route('plans') !== null) { loadPlans().then(function () { render(true); }); }
  }

  window.Planner = {
    normalizeSchedule: normalizeSchedule,
    scheduleDays: scheduleDays,
    isValidDateKey: isValidDateKey
  };

  Promise.all([C.ready, A.ready]).then(loadPlans).then(function () {
    render();
    window.addEventListener('hashchange', function () { loadPlans().then(function () { render(); }); });
    window.addEventListener('cur-changed', onData);
  }).catch(function (e) { root.textContent = 'Could not load: ' + e.message; });
})();
