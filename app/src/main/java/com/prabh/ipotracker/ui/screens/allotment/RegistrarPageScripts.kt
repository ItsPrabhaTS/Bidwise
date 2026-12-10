package com.prabh.ipotracker.ui.screens.allotment

import com.prabh.ipotracker.domain.model.Registrar
import org.json.JSONObject

/**
 * Scripts that fill in a registrar's status page inside the app and report back.
 *
 * Each script runs on every page load. It works out where it is in the registrar's flow, picks
 * the issue from the page's own list by name, fills in the PAN, and either submits (no CAPTCHA)
 * or leaves the cursor in the CAPTCHA box. Results go back through `window.IpoTracker.report`:
 * `ready`, `notListed`, `result` (tables and text of the result area), `message` or `timeout`.
 */
object RegistrarPageScripts {

    fun forRegistrar(registrar: Registrar, companyName: String, pan: String): String? {
        val run = RUN[registrar] ?: return null
        val ctx = JSONObject().put("company", companyName).put("pan", pan).put("key", pan).toString()
        return PRELUDE.replace("__CTX__", ctx).replace("__RUN__", run)
    }

    private val PRELUDE = """
(function () {
  if (window.__ipoTrackerRan) return;
  window.__ipoTrackerRan = true;
  var ctx = __CTX__;
  function report(type, payload) {
    try { window.IpoTracker.report(type, JSON.stringify(payload || {})); } catch (e) {}
  }
  var NOISE = { LIMITED: 1, LTD: 1, IPO: 1, SME: 1, FPO: 1, THE: 1, PVT: 1, PRIVATE: 1 };
  function words(s) {
    var seen = {};
    (s || '').toUpperCase().replace(/&/g, ' AND ').split(/[^A-Z0-9]+/).forEach(function (w) {
      if (w && !NOISE[w]) seen[w] = 1;
    });
    return Object.keys(seen);
  }
  function similarity(a, b) {
    if (!a.length || !b.length) return 0;
    var inB = {}; b.forEach(function (w) { inB[w] = 1; });
    var common = a.filter(function (w) { return inB[w]; }).length;
    var small = Math.min(a.length, b.length), large = Math.max(a.length, b.length);
    if (small >= 2 && large - small === 1 && common === small) return 0.8;
    return common / (a.length + b.length - common);
  }
  function bestMatch(items, textOf) {
    var target = words(ctx.company), best = null, bestScore = 0;
    items.forEach(function (item) {
      var score = similarity(target, words(textOf(item)));
      if (score > bestScore) { best = item; bestScore = score; }
    });
    return bestScore >= 0.8 ? best : null;
  }
  function bestOption(select) {
    if (!select) return null;
    var options = Array.prototype.slice.call(select.options).filter(function (o) {
      return o.value && o.value !== '0';
    });
    return bestMatch(options, function (o) { return o.text; });
  }
  function fire(el, type) {
    var e = document.createEvent('HTMLEvents'); e.initEvent(type, true, true); el.dispatchEvent(e);
  }
  function setValue(el, value) {
    if (!el) return;
    try { el.focus(); } catch (e) {}
    el.value = value; fire(el, 'input'); fire(el, 'change');
  }
  function choose(select, value) {
    if (!select) return;
    select.value = value; fire(select, 'change');
  }
  function textOf(el) { return el ? (el.innerText || '').trim() : ''; }
  function visible(el) { return !!el && el.offsetParent !== null && textOf(el).length > 0; }
  function waitFor(test, then) {
    var start = Date.now();
    (function poll() {
      var found = null; try { found = test(); } catch (e) {}
      if (found) then(found);
      else if (Date.now() - start < 15000) setTimeout(poll, 400);
      else report('timeout', {});
    })();
  }
  function watch(test, then) {
    (function poll() {
      var found = null; try { found = test(); } catch (e) {}
      if (found) then(found); else setTimeout(poll, 600);
    })();
  }
  function lines(root) {
    return ((root || document.body).innerText || '').split('\n').map(function (l) {
      return l.replace(/\s+/g, ' ').trim();
    }).filter(function (l) { return l.length > 0; });
  }
  function rememberPage() {
    try { sessionStorage.setItem('ipoTrackerBase', JSON.stringify(lines())); } catch (e) {}
  }
  function newLines(root) {
    var base = {};
    try { JSON.parse(sessionStorage.getItem('ipoTrackerBase') || '[]').forEach(function (l) { base[l] = 1; }); } catch (e) {}
    return lines(root).filter(function (l) { return !base[l]; }).join('\n');
  }
  function snapshot(root, message, onlyNew) {
    root = root || document.body;
    var tables = root.tagName === 'TABLE' ? [root] : Array.prototype.slice.call(root.querySelectorAll('table'));
    return {
      tables: tables.map(function (t) {
        return Array.prototype.slice.call(t.rows).map(function (r) {
          return Array.prototype.slice.call(r.cells).map(function (c) { return textOf(c).replace(/\s+/g, ' '); });
        }).filter(function (r) { return r.join('').length > 0; });
      }).filter(function (t) { return t.length > 0; }),
      text: (onlyNew ? newLines(root) : lines(root).join('\n')).slice(0, 6000),
      message: message || ''
    };
  }
  function markSubmitted() { try { sessionStorage.setItem('ipoTrackerSubmitted', ctx.key); } catch (e) {} }
  function wasSubmitted() {
    var was = false;
    try {
      was = sessionStorage.getItem('ipoTrackerSubmitted') === ctx.key;
      sessionStorage.removeItem('ipoTrackerSubmitted');
    } catch (e) {}
    return was;
  }
  function submit(form) {
    if (!form) return;
    var button = form.querySelector('button[type=submit], input[type=submit]');
    if (button) button.click(); else form.submit();
  }
  function focusCaptcha(el) {
    if (!el) return;
    if (/captcha/i.test(el.value)) el.value = '';
    try { el.focus(); el.scrollIntoView({ block: 'center' }); } catch (e) {}
  }
  __RUN__
})();
"""

    private val RUN: Map<Registrar, String> = mapOf(
        // Issue list arrives by AJAX; the result is drawn into #tbl_DetSec, and "no record" comes
        // as an alert, which the app intercepts. The page still shows a CAPTCHA box, but its
        // search doesn't check it, so the script submits. If no result appears, the user is asked
        // to complete the page, in case the check is switched back on.
        Registrar.MUFG_INTIME to """
  waitFor(function () {
    var s = document.getElementById('ddlCompany');
    return s && s.options.length > 1 ? s : null;
  }, function (select) {
    var option = bestOption(select);
    if (!option) { report('notListed', {}); return; }
    choose(select, option.value);
    var radio = document.querySelector('input[name="gender"][value="PAN"]');
    if (radio) { radio.checked = true; fire(radio, 'change'); }
    var mode = document.getElementById('hdnval');
    if (mode) mode.value = '1';
    setValue(document.getElementById('txtStat'), ctx.pan);
    report('ready', { listedAs: option.text });
    watch(function () {
      var t = document.getElementById('tbl_DetSec');
      return visible(t) ? t : null;
    }, function (t) { report('result', snapshot(t)); });
    var button = document.getElementById('btnsearc');
    if (button) button.click();
    setTimeout(function () {
      if (!visible(document.getElementById('tbl_DetSec'))) {
        focusCaptcha(document.getElementById('txtCaptch'));
        report('needsInput', {});
      }
    }, 7000);
  });
""",
        // ASP.NET form: the submit posts back, and the result lands in #divgrid1 or #lblmsg.
        Registrar.CAMEO to """
  function grid() { return document.getElementById('divgrid1'); }
  function note() { return textOf(document.getElementById('lblmsg')); }
  if (wasSubmitted()) {
    if (visible(grid())) { report('result', snapshot(grid(), note())); return; }
    if (note()) report('message', { text: note() });
  }
  var select = document.getElementById('drpCompany');
  var option = bestOption(select);
  if (!select) { report('timeout', {}); return; }
  if (!option) { report('notListed', {}); return; }
  choose(select, option.value);
  choose(document.getElementById('ddlUserTypes'), 'PAN NO');
  setValue(document.getElementById('txtfolio'), ctx.pan);
  var button = document.getElementById('btngenerate');
  if (button) button.addEventListener('click', markSubmitted);
  focusCaptcha(document.getElementById('txt_phy_captcha'));
  report('ready', { listedAs: option.text });
  var gridBefore = textOf(grid()), noteBefore = note();
  watch(function () {
    if (visible(grid()) && textOf(grid()) !== gridBefore) return { grid: true };
    if (note() && note() !== noteBefore) return { message: note() };
    return null;
  }, function (found) {
    if (found.grid) report('result', snapshot(grid(), note()));
    else report('message', { text: found.message });
  });
""",
        // Two steps: picking the company posts to display_application.php, which asks for the PAN.
        Registrar.SKYLINE to """
  if (wasSubmitted()) { report('result', snapshot(document.body, '', true)); return; }
  var form = document.getElementById('display_application');
  if (form) {
    var info = document.querySelector('.ipoinfor p');
    report('ready', { listedAs: textOf(info) });
    setValue(form.querySelector('input[name="pan"]'), ctx.pan);
    rememberPage(); markSubmitted(); submit(form);
    setTimeout(function () { report('result', snapshot(document.body, '', true)); }, 9000);
    return;
  }
  var pick = document.getElementById('company');
  if (!pick) { report('timeout', {}); return; }
  var option = bestOption(pick);
  if (!option) { report('notListed', {}); return; }
  choose(pick, option.value);
  if (typeof autocompany !== 'function') document.getElementById('IPOForm').submit();
""",
        // One Django form: company and PAN.
        Registrar.PURVA to """
  if (wasSubmitted()) { report('result', snapshot(document.body, '', true)); return; }
  var form = document.getElementById('ipo-query');
  if (!form) { report('timeout', {}); return; }
  var select = form.querySelector('select[name="company_id"]');
  var option = bestOption(select);
  if (!option) { report('notListed', {}); return; }
  choose(select, option.value);
  setValue(form.querySelector('input[name="panNumber"]'), ctx.pan);
  report('ready', { listedAs: option.text });
  rememberPage(); markSubmitted(); submit(form);
  setTimeout(function () { report('result', snapshot(document.body, '', true)); }, 9000);
""",
        // opt.asp lists each open issue with its own "Search on PAN No" link.
        Registrar.MAS_SERVICES to """
  if (wasSubmitted()) { report('result', snapshot(document.body, '', true)); return; }
  var panInput = document.querySelector('form[name="Frmsearch"] input[name="texthn"]');
  if (panInput) {
    report('ready', { listedAs: sessionStorage.getItem('ipoTrackerIssue') || '' });
    setValue(panInput, ctx.pan);
    rememberPage(); markSubmitted(); submit(panInput.form);
    setTimeout(function () { report('result', snapshot(document.body, '', true)); }, 9000);
    return;
  }
  var issue = null, links = [];
  Array.prototype.slice.call(document.querySelectorAll('u, a')).forEach(function (el) {
    if (el.tagName === 'U') {
      var m = textOf(el).match(/IPO\s*-\s*(.+?)\s*ALLOTMENT STATUS/i);
      if (m) issue = m[1];
    } else if (issue && /PAN/i.test(textOf(el))) {
      links.push({ name: issue, href: el.href }); issue = null;
    }
  });
  var match = bestMatch(links, function (l) { return l.name; });
  if (!match) { report('notListed', {}); return; }
  try { sessionStorage.setItem('ipoTrackerIssue', match.name); } catch (e) {}
  location.href = match.href;
""",
    )
}
