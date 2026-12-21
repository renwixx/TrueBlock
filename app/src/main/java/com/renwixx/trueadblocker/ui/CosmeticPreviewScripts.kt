package com.renwixx.trueadblocker.ui

import com.renwixx.trueadblocker.engine.RuleEngine
import org.json.JSONArray
import org.json.JSONObject

internal const val PREVIEW_MODE_AFTER = 0
internal const val PREVIEW_MODE_HIGHLIGHT = 1
internal const val PREVIEW_MODE_BEFORE = 2
internal const val PREVIEW_MODE_PICK = 3

internal data class DomSelectorHit(
	val count: Int,
	val preview: String,
)

internal data class PickedSelectorCandidate(
	val selector: String,
	val count: Int,
)

internal data class PickedElementInfo(
	val label: String,
	val xpath: String,
	val hasParent: Boolean,
	val candidates: List<PickedSelectorCandidate>,
)


internal fun rootDomainForCosmetic(rawHost: String): String {
	return com.renwixx.trueadblocker.engine.RuleEngine.extractRegistrableDomain(rawHost)
}

internal fun stripMetaCspForPreview(html: String): String {
	return html.replace(
		Regex("""<meta[^>]*http-equiv\s*=\s*["']?Content-Security-Policy["']?[^>]*>""", RegexOption.IGNORE_CASE),
		"",
	)
}

internal fun buildApplyModeJs(
	mode: Int,
	activeSelectors: List<String>,
	customCss: String,
	focusedSelector: String?,
	pickerSelector: String,
	isPickerHidePreview: Boolean,
): String {
	val selsJson = JSONArray(activeSelectors).toString()
	val customJson = JSONObject.quote(customCss)
	val focusJson = JSONObject.quote(focusedSelector.orEmpty())
	val pickSelJson = JSONObject.quote(pickerSelector)
	val isPickMode = mode == PREVIEW_MODE_PICK
	val isHidePrev = isPickerHidePreview

	return """
		(function(){
			window.__tbPickMode = $isPickMode;
			// Unlock scroll-lock traps left by hidden modals/cookie-walls or truncated SSR snapshots
			try {
				var unlockStyle = document.getElementById('tb-scroll-unlock');
				if (!unlockStyle) {
					unlockStyle = document.createElement('style');
					unlockStyle.id = 'tb-scroll-unlock';
					unlockStyle.textContent = 'html,body{overflow-y:auto!important;overscroll-behavior-y:auto!important;touch-action:pan-x pan-y!important;}';
					(document.head || document.documentElement).appendChild(unlockStyle);
				}
				var roots = [document.documentElement, document.body];
				for (var r = 0; r < roots.length; r++) {
					var elRoot = roots[r];
					if (!elRoot) continue;
					var cs = window.getComputedStyle(elRoot);
					if (cs && (cs.overflowY === 'hidden' || cs.overflow === 'hidden' || cs.overflowY === 'clip')) {
						elRoot.style.setProperty('overflow-y', 'auto', 'important');
						elRoot.style.setProperty('overflow', 'visible auto', 'important');
					}
					if (elRoot === document.body && cs && cs.position === 'fixed') {
						elRoot.style.setProperty('position', 'static', 'important');
					}
					if (cs && cs.touchAction === 'none') {
						elRoot.style.setProperty('touch-action', 'pan-x pan-y', 'important');
					}
				}
			} catch(e) {}
			var s = document.getElementById('tb-preview-style');
			if (!s) {
				s = document.createElement('style');
				s.id = 'tb-preview-style';
				(document.head || document.documentElement).appendChild(s);
			}
			var mode = $mode;
			var sels = $selsJson;
			var customCss = $customJson;
			var focusSel = $focusJson;
			var pickSel = $pickSelJson;
			var hidePrev = $isHidePrev;
			var rules = [];

			if (mode === $PREVIEW_MODE_BEFORE) {
				s.textContent = '';
				return;
			}

			if (mode === $PREVIEW_MODE_AFTER) {
				for (var i = 0; i < sels.length; i++) {
					try {
						document.querySelector(sels[i]);
						rules.push(sels[i] + '{display:none!important;visibility:hidden!important;}');
					} catch(e) {}
				}
				if (customCss) rules.push(customCss);
				s.textContent = rules.join('\n');
				return;
			}

			if (mode === $PREVIEW_MODE_HIGHLIGHT) {
				if (focusSel) {
					try {
						var el = document.querySelector(focusSel);
						if (el) el.scrollIntoView({behavior:'smooth', block:'center'});
						rules.push(focusSel + '{display:block!important;visibility:visible!important;opacity:1!important;outline:3px solid #FF4757!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(255,71,87,0.28)!important;}');
					} catch(e) {}
				} else {
					for (var j = 0; j < sels.length; j++) {
						try {
							document.querySelector(sels[j]);
							rules.push(sels[j] + '{outline:3px solid #FF4757!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(245,166,35,0.34)!important;}');
						} catch(e) {}
					}
				}
				s.textContent = rules.join('\n');
				return;
			}

			if (mode === $PREVIEW_MODE_PICK) {
				if (pickSel) {
					try {
						if (hidePrev) {
							rules.push(pickSel + '{display:none!important;visibility:hidden!important;}');
						} else {
							rules.push(pickSel + '{outline:3px solid #2979FF!important;outline-offset:-2px!important;box-shadow:inset 0 0 0 9999px rgba(41,121,255,0.26)!important;}');
						}
					} catch(e) {}
				}
				s.textContent = rules.join('\n');
			}
		})();
	""".trimIndent()
}

internal fun buildPickerBootstrapJs(): String {
	return """
		(function(){
			if (window.__tbPickerReady) return;
			window.__tbPickerReady = true;
			window.__tbPickMode = false;
			window.__tbPickedEl = null;

			function cssEsc(v) {
				var s = String(v);
				if (window.CSS && typeof window.CSS.escape === 'function') return window.CSS.escape(s);
				return s.replace(/([^\w-])/g, '\\$1').replace(/^(\d)/, '\\3$1 ').replace(/^-(\d)/, '-\\3$1 ');
			}

			function buildFullXPath(el) {
				var segs = [];
				var cur = el;
				while (cur && cur.nodeType === 1) {
					var tag = (cur.tagName || '').toLowerCase();
					var idx = 1;
					var sib = cur.previousElementSibling;
					while (sib) {
						if ((sib.tagName || '').toLowerCase() === tag) idx++;
						sib = sib.previousElementSibling;
					}
					var sameTagCount = idx;
					var nextSib = cur.nextElementSibling;
					while (nextSib) {
						if ((nextSib.tagName || '').toLowerCase() === tag) sameTagCount++;
						nextSib = nextSib.nextElementSibling;
					}
					segs.unshift(sameTagCount > 1 ? (tag + '[' + idx + ']') : tag);
					cur = cur.parentElement;
				}
				return '/' + segs.join('/');
			}

			function buildStructuralCssPath(el) {
				var segs = [];
				var cur = el;
				var depth = 0;
				while (cur && cur.nodeType === 1 && depth < 12) {
					var tag = (cur.tagName || '').toLowerCase();
					if (tag === 'html') break;
					if (tag === 'body') {
						segs.unshift('body');
						break;
					}
					var idx = 1;
					var sib = cur.previousElementSibling;
					while (sib) {
						if ((sib.tagName || '').toLowerCase() === tag) idx++;
						sib = sib.previousElementSibling;
					}
					var hasSame = idx > 1;
					if (!hasSame) {
						var ns = cur.nextElementSibling;
						while (ns) {
							if ((ns.tagName || '').toLowerCase() === tag) { hasSame = true; break; }
							ns = ns.nextElementSibling;
						}
					}
					segs.unshift(hasSame ? (tag + ':nth-of-type(' + idx + ')') : tag);
					cur = cur.parentElement;
					depth++;
				}
				return segs.join(' > ');
			}

			function buildCandidates(el) {
				var out = [];
				var seen = {};
				function add(sel) {
					if (!sel || seen[sel]) return;
					try {
						var cnt = document.querySelectorAll(sel).length;
						if (cnt > 0) {
							seen[sel] = true;
							out.push({s: sel, c: cnt});
						}
					} catch(e) {}
				}
				var tag = (el.tagName || '').toLowerCase();
				if (el.id && el.id.trim()) {
					add('#' + cssEsc(el.id.trim()));
				}
				if (typeof el.className === 'string' && el.className.trim()) {
					var cls = el.className.trim().split(/\s+/).filter(function(c){ return c && c.length < 48; });
					if (cls.length >= 2) add(tag + '.' + cssEsc(cls[0]) + '.' + cssEsc(cls[1]));
					for (var i = 0; i < Math.min(cls.length, 3); i++) {
						add('.' + cssEsc(cls[i]));
						add(tag + '.' + cssEsc(cls[i]));
					}
				}
				var attrs = ['data-ad-slot', 'data-ad', 'data-testid', 'data-component', 'aria-label', 'name', 'role'];
				for (var a = 0; a < attrs.length; a++) {
					var val = el.getAttribute && el.getAttribute(attrs[a]);
					if (val && val.length <= 48 && val.indexOf('\n') < 0 && val.indexOf('\r') < 0) {
						add(tag + '[' + attrs[a] + '="' + val.replace(/\\/g, '\\\\').replace(/"/g, '\\"') + '"]');
					}
				}
				var structural = buildStructuralCssPath(el);
				if (structural) add(structural);
				if (el.parentElement) {
					var p = el.parentElement;
					var pTag = (p.tagName || '').toLowerCase();
					var pPrefix = p.id ? ('#' + cssEsc(p.id)) : (typeof p.className === 'string' && p.className.trim() ? ('.' + cssEsc(p.className.trim().split(/\s+/)[0])) : pTag);
					if (pPrefix) add(pPrefix + ' > ' + tag);
				}
				add(tag);
				return out.slice(0, 9);
			}

			function emitElement(el) {
				if (!el || el === document.documentElement || el === document.body) return;
				window.__tbPickedEl = el;
				var tag = (el.tagName || '').toLowerCase();
				var id = el.id ? ('#' + el.id) : '';
				var cls = (typeof el.className === 'string' && el.className.trim()) ? ('.' + el.className.trim().split(/\s+/).slice(0,2).join('.')) : '';
				var hasParent = !!(el.parentElement && el.parentElement !== document.body && el.parentElement !== document.documentElement);
				var payload = {
					label: '<' + tag + id + cls + '>',
					xpath: buildFullXPath(el),
					hasParent: hasParent,
					candidates: buildCandidates(el)
				};
				if (window.TbPicker && window.TbPicker.onElementPicked) {
					window.TbPicker.onElementPicked(JSON.stringify(payload));
				}
			}

			window.__tbPickParent = function() {
				if (window.__tbPickedEl && window.__tbPickedEl.parentElement) {
					emitElement(window.__tbPickedEl.parentElement);
				}
			};

			var __tbTouchX = 0, __tbTouchY = 0, __tbDragged = false;
			document.addEventListener('touchstart', function(e) {
				if (e.touches && e.touches.length > 0) {
					__tbTouchX = e.touches[0].clientX;
					__tbTouchY = e.touches[0].clientY;
					__tbDragged = false;
				}
			}, { capture: true, passive: true });
			document.addEventListener('touchmove', function(e) {
				if (e.touches && e.touches.length > 0) {
					var dx = Math.abs(e.touches[0].clientX - __tbTouchX);
					var dy = Math.abs(e.touches[0].clientY - __tbTouchY);
					if (dx > 12 || dy > 12) __tbDragged = true;
				}
			}, { capture: true, passive: true });

			document.addEventListener('click', function(e) {
				if (!window.__tbPickMode) return;
				if (__tbDragged) {
					__tbDragged = false;
					return;
				}
				e.preventDefault();
				e.stopPropagation();
				emitElement(e.target);
			}, true);
		})();
	""".trimIndent()
}

internal fun parsePickedElementPayload(raw: String): PickedElementInfo? {
	return runCatching {
		val obj = JSONObject(raw)
		val label = obj.optString("label", "")
		val xpath = obj.optString("xpath", "")
		val hasParent = obj.optBoolean("hasParent", false)
		val arr = obj.optJSONArray("candidates") ?: JSONArray()
		val cands = ArrayList<PickedSelectorCandidate>(arr.length())
		for (i in 0 until arr.length()) {
			val item = arr.optJSONObject(i) ?: continue
			val sel = item.optString("s", "").trim()
			val cnt = item.optInt("c", 0)
			if (sel.isNotEmpty() && cnt > 0)
				cands.add(PickedSelectorCandidate(sel, cnt))
		}
		PickedElementInfo(label, xpath, hasParent, cands)
	}.getOrNull()
}

internal fun buildDomScanJs(selectors: List<String>): String {
	val arr = JSONArray(selectors)
	return """
		(function(){
			var sels = $arr;
			var out = [];
			for (var i = 0; i < sels.length; i++) {
				var sel = sels[i];
				try {
					var nodes = document.querySelectorAll(sel);
					if (nodes && nodes.length > 0) {
						var first = nodes[0];
						var tag = (first.tagName || '').toLowerCase();
						var id = first.id ? ('#' + first.id) : '';
						var cls = (typeof first.className === 'string' && first.className.trim()) ? ('.' + first.className.trim().split(/\s+/).slice(0,2).join('.')) : '';
						var txt = (first.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 36);
						out.push({s: sel, c: nodes.length, p: '<' + tag + id + cls + '>' + (txt ? ' ' + txt : '')});
					}
				} catch(e) {}
			}
			return JSON.stringify(out);
		})();
	""".trimIndent()
}

internal fun parseDomScanResult(rawJsResult: String?): Map<String, DomSelectorHit> {
	if (rawJsResult.isNullOrBlank() || rawJsResult == "null")
		return emptyMap()
	return runCatching {
		val unwrapped = if (rawJsResult.startsWith("\"") && rawJsResult.endsWith("\"")) {
			org.json.JSONTokener(rawJsResult).nextValue() as? String ?: return emptyMap()
		} else {
			rawJsResult
		}
		val arr = JSONArray(unwrapped)
		val out = HashMap<String, DomSelectorHit>(arr.length())
		for (i in 0 until arr.length()) {
			val o = arr.optJSONObject(i) ?: continue
			val sel = o.optString("s", "")
			val cnt = o.optInt("c", 0)
			val prev = o.optString("p", "")
			if (sel.isNotEmpty() && cnt > 0)
				out[sel] = DomSelectorHit(cnt, prev)
		}
		out
	}.getOrDefault(emptyMap())
}
