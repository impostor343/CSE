// Shared session pieces: the full detail page (every workbook field), status chip, and action buttons.
(function () {
  'use strict';
  var C = window.Curriculum, A = window.State, h = U.h;
  var V = {};
  V.chip = function (d) { var s = A.status(d); return h('span', { class: 'chip st-' + s, text: U.STATUS[s] }); };
  V.btn = function (label, cls, fn) { return h('button', { type: 'button', class: 'btn ' + (cls || ''), onclick: fn, text: label }); };
  V.refresh = function () { window.dispatchEvent(new CustomEvent('cur-changed')); };
  function act(fn) { return function () { fn().then(V.refresh, function (e) { alert('Could not save: ' + ((e && e.message) || e)); }); }; }

  V.actions = function (d) {   // Start / Mark Done / Skip / Reopen. Opening a session never completes it.
    var s = A.status(d), w = h('div', { class: 'btnrow' });
    if (s === 'completed') { w.appendChild(V.btn('Reopen (undo done)', 'ghost', act(function () { return A.reopen(d); }))); return w; }
    if (s !== 'in-progress') { w.appendChild(V.btn('Start Learning', 'ghost', act(function () { return A.start(d); }))); }
    w.appendChild(V.btn('Mark Done', 'primary', act(function () { return A.markDone(d); })));
    if (s === 'skipped') { w.appendChild(V.btn('Return to it', 'ghost', act(function () { return A.unskip(d); }))); }
    else { w.appendChild(V.btn('Skip', 'ghost', act(function () { return A.skip(d); }))); }
    return w;
  };
  V.completedLine = function (d) { var c = A.completion(d); return c ? h('p', { class: 'done-line', text: 'Completed: ' + U.stamp(c.completedAt) }) : null; };

  function row(label, value) { return value ? h('div', { class: 'row' }, h('span', { class: 'lab', text: label }), h('span', { class: 'val', text: String(value) })) : null; }
  function sec(title) { var kids = [].slice.call(arguments, 1).filter(Boolean); if (!kids.length) { return null; } return h('section', { class: 'card' }, h('h3', { text: title }), kids); }

  V.hasStructuredReview = function (st) {
    if (!st || typeof st !== 'object') { return false; }
    return (typeof st.rating === 'number' && isFinite(st.rating)) ||
      (typeof st.understandingRating === 'number' && isFinite(st.understandingRating)) ||
      !!(st.difficulty || st.writtenReview || st.keyTakeaways || st.whatWasLearned ||
        st.needsRevision || st.goodThings || st.badThings || st.tagsCsv || st.reviewId || st.reviewUpdatedAt);
  };

  V.reviewEditor = function (d, opts) {
    var st = A.sessionState(d) || {};
    var s = C.session(d);
    var sid = (s && s.id) ? String(s.id) : ('D' + String(d).padStart(4, '0'));
    var wrap = h('div', { class: 'luma-rev' });
    var summary = h('div', { class: 'luma-rev-summary' });

    function paintSummary(cur) {
      summary.replaceChildren();
      if (typeof cur.rating === 'number' && isFinite(cur.rating)) {
        summary.appendChild(h('span', { class: 'luma-rev-pill', text: '★ ' + cur.rating + '/5' }));
      }
      if (typeof cur.understandingRating === 'number' && isFinite(cur.understandingRating)) {
        summary.appendChild(h('span', { class: 'luma-rev-pill', text: 'Understanding ' + cur.understandingRating + '/5' }));
      }
      if (cur.difficulty) {
        summary.appendChild(h('span', { class: 'luma-rev-pill', text: cur.difficulty }));
      }
      if (cur.needsRevision || cur.checkStatus === 'review') {
        summary.appendChild(h('span', { class: 'luma-rev-pill is-warn', text: 'Needs revision' }));
      }
      if (cur.reviewUpdatedAt) {
        summary.appendChild(h('span', { class: 'muted small', text: 'Updated ' + U.stamp(cur.reviewUpdatedAt) }));
      }
      summary.hidden = !summary.childNodes.length;
    }
    paintSummary(st);
    wrap.appendChild(summary);

    var ratingSel = h('select', { 'aria-label': 'Overall rating' },
      h('option', { value: '', text: 'Not rated' }),
      ['1', '1.5', '2', '2.5', '3', '3.5', '4', '4.5', '5'].map(function (v) {
        var o = h('option', { value: v, text: '★ ' + v + ' / 5' });
        if (typeof st.rating === 'number' && String(st.rating) === v) { o.selected = true; }
        return o;
      }));

    var undSel = h('select', { 'aria-label': 'Understanding rating (1 to 5)' },
      h('option', { value: '', text: 'Not rated' }),
      [['1', '1 · Needs work'], ['2', '2 · Partial'], ['3', '3 · Good'], ['4', '4 · Strong'], ['5', '5 · Mastered']].map(function (p) {
        var o = h('option', { value: p[0], text: p[1] });
        if (typeof st.understandingRating === 'number' && String(st.understandingRating) === p[0]) { o.selected = true; }
        return o;
      }));

    var diffSel = h('select', { 'aria-label': 'Session difficulty' },
      h('option', { value: '', text: 'Select…' }),
      ['Easy', 'Medium', 'Hard'].map(function (v) {
        var o = h('option', { value: v, text: v });
        if (String(st.difficulty || '').toLowerCase() === v.toLowerCase()) { o.selected = true; }
        return o;
      }));

    wrap.appendChild(h('div', { class: 'luma-rev-grid' },
      h('label', { class: 'luma-rev-field' }, h('span', { text: 'Rating' }), ratingSel),
      h('label', { class: 'luma-rev-field' }, h('span', { text: 'Understanding (1–5)' }), undSel),
      h('label', { class: 'luma-rev-field' }, h('span', { text: 'Difficulty' }), diffSel)));

    var revCb = h('input', { type: 'checkbox' });
    revCb.checked = !!(st.needsRevision || st.checkStatus === 'review');
    wrap.appendChild(h('label', { class: 'luma-rev-check' }, revCb, h('span', { text: 'Needs revision later' })));

    function mkArea(labelText, val, ph, rows) {
      var ta = h('textarea', { rows: rows || 2, placeholder: ph, 'aria-label': labelText });
      ta.value = val || '';
      wrap.appendChild(h('label', { class: 'luma-rev-field' }, h('span', { text: labelText }), ta));
      return ta;
    }
    function mkInput(labelText, val, ph) {
      var inp = h('input', { type: 'text', placeholder: ph, 'aria-label': labelText });
      inp.value = val || '';
      wrap.appendChild(h('label', { class: 'luma-rev-field' }, h('span', { text: labelText }), inp));
      return inp;
    }

    var learnedIn = mkArea('What was learned', st.whatWasLearned || '', 'Core concepts or code patterns learned…', 2);
    var takeIn = mkArea('Key takeaways', st.keyTakeaways || '', 'Bullet points you want to remember…', 2);
    var reviewIn = mkArea('Written review', st.writtenReview || st.review || '', 'Overall reflection on this session…', 2);
    var notesIn = (opts && opts.compact) ? null : mkArea('Personal notes', st.personalNotes || st.notes || st.whatDid || '', 'Your personal notes for this session…', 3);
    var goodIn = mkInput('Good things', st.goodThings || '', 'What went smoothly?');
    var badIn = mkInput('Bad things / blockers', st.badThings || st.remarks || '', 'What slowed you down?');
    var tagsIn = mkInput('Tags (comma-separated)', st.tagsCsv || '', sid + ', Bytewise');

    var statusEl = h('span', { class: 'muted small', role: 'status' });
    function persist() {
      var nowIso = new Date().toISOString();
      var patch = {
        rating: ratingSel.value ? parseFloat(ratingSel.value) : null,
        understandingRating: undSel.value ? parseInt(undSel.value, 10) : null,
        difficulty: diffSel.value || '',
        needsRevision: !!revCb.checked,
        whatWasLearned: learnedIn.value,
        keyTakeaways: takeIn.value,
        writtenReview: reviewIn.value,
        review: reviewIn.value,
        goodThings: goodIn.value,
        badThings: badIn.value,
        remarks: badIn.value,
        tagsCsv: tagsIn.value,
        reviewUpdatedAt: nowIso
      };
      if (notesIn) {
        patch.personalNotes = notesIn.value;
        patch.notes = notesIn.value;
      }
      return A.saveSession(d, patch).then(function () {
        paintSummary(A.sessionState(d) || patch);
        statusEl.textContent = (window.LumaSync && window.LumaSync.isNative())
          ? 'Saved & queued for Luma ✓'
          : 'Saved on this device ✓';
      }, function (e) {
        statusEl.textContent = 'Could not save: ' + ((e && e.message) || e);
      });
    }

    var saveBtn = h('button', { type: 'button', class: 'btn primary', text: 'Save review', onclick: persist });
    wrap.appendChild(h('div', { class: 'btnrow' }, saveBtn, statusEl));
    return wrap;
  };

  function add(n, c) { if (c) { n.appendChild(c); } }
  V.detail = function (d) {
    var s = C.session(d), mod = C.module(s.moduleId), proj = s.projectId ? C.project(s.projectId) : null, node = h('div', { class: 'detail' });
    add(node, h('p', { class: 'eyebrow', text: U.dayLabel(d, C.total) }));
    add(node, h('h2', { text: s.title }));
    add(node, h('p', { class: 'muted' }, V.chip(d), ' ', s.module + ' · session ' + s.moduleDay + ' of ' + s.moduleTotal));
    add(node, V.completedLine(d)); add(node, V.actions(d));
    var links = function (arr) { return arr.length ? h('div', { class: 'links' }, arr.map(function (u) { return h('a', { href: u, target: '_blank', rel: 'noopener', text: u }); })) : null; };
    add(node, sec('Overview', row('Phase', s.phase), row('Semester target', s.semester), row('Domain', s.domain),
      h('div', { class: 'row' }, h('span', { class: 'lab', text: 'Module' }), h('a', { class: 'val', href: '#progress/topic/' + mod.id, text: s.module })), row('Suggested time', s.time)));
    add(node, sec('Learning objective', h('p', { text: s.outcome })));
    add(node, sec('What to do in this session', h('p', { text: s.task })));
    add(node, sec('Practice', h('p', { text: s.practice }), row('Practice type', s.practiceType), row('Platform guidance', s.platform)));
    add(node, sec('Resources', row('Free resource', s.resource), links(s.resourceLinks)));
    add(node, sec('Project', proj ? h('div', { class: 'row' }, h('span', { class: 'lab', text: 'Project' }), h('a', { class: 'val', href: '#projects/' + proj.id, text: proj.name })) : null,
      row('Checkpoint', s.checkpoint), row('Project action', s.projectAction), row('Folder / file guidance', s.folder), row('GitHub action', s.github)));
    var offs = C.meta.revisionOffsets.map(function (o) { return d + o <= C.total ? 'Day ' + (d + o) : null; }).filter(Boolean);
    add(node, sec('Revision and mastery', row('Revision instruction', s.revision), row('Re-check after sessions', offs.length ? offs.join(', ') + ' (curriculum days, not calendar dates)' : null), row('Exit check', s.mastery)));
    var vers = []; C.projects.forEach(function (p) { p.versions.forEach(function (v) { if (v.targetDay === d) { vers.push(h('div', { class: 'row' }, h('span', { class: 'lab', text: 'Version target' }), h('a', { class: 'val', href: '#projects/' + p.id, text: p.name + ' ' + v.name + ' (planning reference only)' }))); } }); });
    add(node, sec('Project versions targeting this day', vers));
    add(node, sec('Session review & notes', V.reviewEditor(d)));
    add(node, sec('Workbook fields kept as given', row('Workbook status', s.workbookStatus), row('Workbook remarks', s.workbookRemarks)));
    var nav = h('div', { class: 'btnrow' });
    if (d > 1) { nav.appendChild(h('a', { class: 'btn ghost', href: '#calendar/day/' + (d - 1), text: '← Day ' + (d - 1) })); }
    nav.appendChild(h('a', { class: 'btn ghost', href: '#calendar/' + C.groupOf(d), text: 'Days ' + C.groups()[C.groupOf(d)].from + '–' + C.groups()[C.groupOf(d)].to }));
    if (d < C.total) { nav.appendChild(h('a', { class: 'btn ghost', href: '#calendar/day/' + (d + 1), text: 'Day ' + (d + 1) + ' →' })); }
    add(node, nav); return node;
  };
  window.SessionView = V;
})();
