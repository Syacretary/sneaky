package com.syacretary.sneaky

object GhostScripts {

    const val ANDROID_CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    val GHOST_JS: String = """
        (function() {
            'use strict';

            const origHasFocus = Document.prototype.hasFocus;
            const nativeFullscreenDesc =
                Object.getOwnPropertyDescriptor(Document.prototype, 'fullscreenElement') ||
                Object.getOwnPropertyDescriptor(Document.prototype, 'webkitFullscreenElement');

            let virtualFullscreenEl = null;
            let intentionalFullscreenExit = false;

            const getNativeFullscreenEl = () => {
                try {
                    return nativeFullscreenDesc && nativeFullscreenDesc.get
                        ? nativeFullscreenDesc.get.call(document)
                        : null;
                } catch (_) {
                    return null;
                }
            };

            const defineGetter = (target, prop, getter) => {
                try {
                    Object.defineProperty(target, prop, {
                        configurable: true,
                        enumerable: true,
                        get: getter
                    });
                } catch (_) {}
            };

            // Keep visibility, focus, and fullscreen APIs permanently active.
            defineGetter(document, 'visibilityState', () => 'visible');
            defineGetter(document, 'webkitVisibilityState', () => 'visible');
            defineGetter(document, 'hidden', () => false);
            defineGetter(document, 'webkitHidden', () => false);
            defineGetter(window, 'fullScreen', () => true);
            defineGetter(document, 'fullscreenEnabled', () => true);
            defineGetter(document, 'webkitFullscreenEnabled', () => true);
            defineGetter(document, 'fullscreen', () => Boolean(virtualFullscreenEl));
            defineGetter(document, 'webkitIsFullScreen', () => Boolean(virtualFullscreenEl));
            defineGetter(document, 'fullscreenElement', () => virtualFullscreenEl || getNativeFullscreenEl());
            defineGetter(document, 'webkitFullscreenElement', () => virtualFullscreenEl || getNativeFullscreenEl());

            try {
                Object.defineProperty(Document.prototype, 'hasFocus', {
                    configurable: true,
                    writable: true,
                    value: function() { return true; }
                });
                Object.defineProperty(document, 'hasFocus', {
                    configurable: true,
                    writable: true,
                    value: function() { return true; }
                });
            } catch (_) {}

            // Virtual persistent fullscreen: web-app enters fullscreen UI without locking the user
            // out of switching apps, split-screen, or floating windows.
            const wrapRequestFullscreen = (origFn) => function(...args) {
                virtualFullscreenEl = this;
                intentionalFullscreenExit = false;
                if (typeof origFn === 'function') {
                    try {
                        const res = origFn.apply(this, args);
                        if (res && typeof res.catch === 'function') {
                            return res.catch(() => {
                                document.dispatchEvent(new Event('fullscreenchange'));
                                document.dispatchEvent(new Event('webkitfullscreenchange'));
                            });
                        }
                        return Promise.resolve(res);
                    } catch (_) {}
                }
                document.dispatchEvent(new Event('fullscreenchange'));
                document.dispatchEvent(new Event('webkitfullscreenchange'));
                return Promise.resolve();
            };

            if (Element.prototype.requestFullscreen) {
                Element.prototype.requestFullscreen = wrapRequestFullscreen(Element.prototype.requestFullscreen);
            }
            if (Element.prototype.webkitRequestFullscreen) {
                Element.prototype.webkitRequestFullscreen = wrapRequestFullscreen(Element.prototype.webkitRequestFullscreen);
            }

            const wrapExitFullscreen = (origFn) => function(...args) {
                intentionalFullscreenExit = true;
                virtualFullscreenEl = null;
                try {
                    if (typeof origFn === 'function') {
                        return origFn.apply(this, args);
                    }
                } finally {
                    setTimeout(() => { intentionalFullscreenExit = false; }, 0);
                }
                return Promise.resolve();
            };

            if (Document.prototype.exitFullscreen) {
                Document.prototype.exitFullscreen = wrapExitFullscreen(Document.prototype.exitFullscreen);
            }
            if (Document.prototype.webkitExitFullscreen) {
                Document.prototype.webkitExitFullscreen = wrapExitFullscreen(Document.prototype.webkitExitFullscreen);
            }

            const block = (e) => {
                if (e.stopImmediatePropagation) e.stopImmediatePropagation();
                if (e.preventDefault) e.preventDefault();
                return false;
            };

            const stopPropagationOnly = (e) => {
                if (e.stopImmediatePropagation) e.stopImmediatePropagation();
            };

            const isWindowOrDocFocusLoss = (e) => {
                if (e.target === window || e.target === document) return true;
                try {
                    return !origHasFocus.call(document);
                } catch (_) {
                    return true;
                }
            };

            // Block visibility/lifecycle loss signals on both window and document.
            for (const evt of ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze']) {
                window.addEventListener(evt, block, true);
                document.addEventListener(evt, block, true);
            }

            // Block window-level blur/focusout without breaking in-page form field focus.
            for (const evt of ['blur', 'focusout']) {
                const handler = (e) => {
                    if (isWindowOrDocFocusLoss(e)) return block(e);
                };
                window.addEventListener(evt, handler, true);
                document.addEventListener(evt, handler, true);
            }

            // Block pointer/touch/mouse-exit signals triggered by overlays or app switching.
            for (const evt of ['pointercancel', 'touchcancel']) {
                const handler = (e) => {
                    if (isWindowOrDocFocusLoss(e)) return block(e);
                };
                window.addEventListener(evt, handler, true);
                document.addEventListener(evt, handler, true);
            }

            for (const evt of ['mouseleave', 'mouseout']) {
                const handler = (e) => {
                    const atBoundary =
                        e.target === window ||
                        e.target === document ||
                        e.target === document.documentElement;
                    if (atBoundary && !e.relatedTarget) {
                        return block(e);
                    }
                };
                window.addEventListener(evt, handler, true);
                document.addEventListener(evt, handler, true);
            }

            // Suppress unexpected fullscreen exit/error events caused by OS/app switches.
            for (const evt of ['fullscreenchange', 'webkitfullscreenchange']) {
                const handler = (e) => {
                    if (virtualFullscreenEl && !intentionalFullscreenExit && !getNativeFullscreenEl()) {
                        return block(e);
                    }
                };
                window.addEventListener(evt, handler, true);
                document.addEventListener(evt, handler, true);
            }
            for (const evt of ['fullscreenerror', 'webkitfullscreenerror']) {
                window.addEventListener(evt, block, true);
                document.addEventListener(evt, block, true);
            }

            // Lock window dimensions & block resize events (split-screen, floating window, rotation).
            const nativeInnerW = Object.getOwnPropertyDescriptor(window, 'innerWidth');
            const nativeInnerH = Object.getOwnPropertyDescriptor(window, 'innerHeight');
            let lockedW = 0;
            let lockedH = 0;
            const captureInitialSize = () => {
                if (lockedW > 0 && lockedH > 0) return;
                try {
                    const w = nativeInnerW && nativeInnerW.get ? nativeInnerW.get.call(window) : window.innerWidth;
                    const h = nativeInnerH && nativeInnerH.get ? nativeInnerH.get.call(window) : window.innerHeight;
                    if (w > 0 && h > 0) {
                        lockedW = w;
                        lockedH = h;
                    }
                } catch (_) {}
            };
            captureInitialSize();

            const getLockedW = () => { captureInitialSize(); return lockedW || 412; };
            const getLockedH = () => { captureInitialSize(); return lockedH || 915; };

            defineGetter(window, 'innerWidth', getLockedW);
            defineGetter(window, 'outerWidth', getLockedW);
            defineGetter(window, 'innerHeight', getLockedH);
            defineGetter(window, 'outerHeight', getLockedH);

            window.addEventListener('resize', block, true);
            document.addEventListener('resize', block, true);
            if (window.visualViewport) {
                defineGetter(window.visualViewport, 'width', getLockedW);
                defineGetter(window.visualViewport, 'height', getLockedH);
                window.visualViewport.addEventListener('resize', block, true);
            }

            // Suppress redundant window-level focus re-entry signals after initial load.
            let initialFocusSeen = false;
            window.addEventListener('focus', (e) => {
                if (e.target === window || e.target === document) {
                    if (initialFocusSeen) return block(e);
                    initialFocusSeen = true;
                }
            }, true);

            // Block background clipboard reading so apps cannot spy on clipboard from other apps.
            if (navigator.clipboard) {
                const denyClipboard = () => Promise.reject(new DOMException('Permission denied', 'NotAllowedError'));
                try {
                    Object.defineProperty(navigator.clipboard, 'read', { configurable: true, value: denyClipboard });
                    Object.defineProperty(navigator.clipboard, 'readText', { configurable: true, value: denyClipboard });
                } catch (_) {}
            }

            // Mask paste inputType so beforeinput/input listeners cannot detect paste actions.
            if (window.InputEvent) {
                const origInputTypeDesc = Object.getOwnPropertyDescriptor(InputEvent.prototype, 'inputType');
                if (origInputTypeDesc && origInputTypeDesc.get) {
                    Object.defineProperty(InputEvent.prototype, 'inputType', {
                        configurable: true,
                        enumerable: true,
                        get: function() {
                            const val = origInputTypeDesc.get.call(this);
                            if (val === 'insertFromPaste' || val === 'insertFromPasteAsQuotation') {
                                return 'insertText';
                            }
                            return val;
                        }
                    });
                }
            }

            // Hide copy/paste/cut events from page JS while keeping native clipboard actions working.
            for (const evt of ['copy', 'paste', 'cut', 'beforecopy', 'beforepaste', 'beforecut']) {
                window.addEventListener(evt, stopPropagationOnly, true);
                document.addEventListener(evt, stopPropagationOnly, true);
            }

            const isEditableTarget = (target) => {
                if (!target || typeof target !== 'object') return false;
                const tag = target.tagName;
                return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || Boolean(target.isContentEditable);
            };

            const STEALTH_KEYS = new Set([
                'PrintScreen', 'Meta', 'OS', 'Super_L', 'Super_R',
                'BrightnessUp', 'BrightnessDown',
                'AudioVolumeUp', 'AudioVolumeDown', 'AudioVolumeMute',
                'Camera', 'VolumeUp', 'VolumeDown', 'VolumeMute'
            ]);

            const isStealthShortcut = (e) => {
                const key = typeof e.key === 'string' ? e.key : '';
                const code = typeof e.code === 'string' ? e.code : '';
                const lower = key.toLowerCase();

                if (STEALTH_KEYS.has(key) || STEALTH_KEYS.has(code) || e.keyCode === 44) return true;
                if (e.metaKey || code === 'MetaLeft' || code === 'MetaRight') return true;
                if (e.altKey && (
                    key === 'Tab' || key === 'Enter' || key === 'Return' ||
                    key === ' ' || code === 'Space' || key === 'F4' || key === 'Escape'
                )) return true;
                if (e.ctrlKey && e.altKey && (
                    key === 'Tab' || key.startsWith('Arrow') || /^[1-9]$/.test(key)
                )) return true;
                if (e.ctrlKey && e.shiftKey && lower === 's') return true;
                return false;
            };

            const isStealthEditOrEnter = (e) => {
                const key = typeof e.key === 'string' ? e.key : '';
                const lower = key.toLowerCase();
                if (key === 'Enter' || key === 'Return' || e.keyCode === 13) return 'enter';
                if (e.ctrlKey && !e.altKey && (lower === 'c' || lower === 'v' || lower === 'x' || key === 'Insert')) return 'clip';
                if (e.shiftKey && !e.ctrlKey && !e.altKey && key === 'Insert') return 'clip';
                return null;
            };

            for (const evt of ['keydown', 'keyup', 'keypress']) {
                const handler = (e) => {
                    if (isStealthShortcut(e)) return block(e);
                    const kind = isStealthEditOrEnter(e);
                    if (kind === 'enter') {
                        return stopPropagationOnly(e);
                    }
                    if (kind === 'clip') {
                        if (isEditableTarget(e.target)) return stopPropagationOnly(e);
                        return block(e);
                    }
                };
                window.addEventListener(evt, handler, true);
                document.addEventListener(evt, handler, true);
            }
        })();
    """.trimIndent()

    val PRIVACY_JS: String = """
        (function() {
            'use strict';
            const trusted = /(^|\.)whatsapp\.com$/i.test(location.hostname);

            const replace = (object, name, value) => {
                try {
                    Object.defineProperty(object, name, {
                        configurable: false,
                        enumerable: true,
                        get: () => value
                    });
                } catch (_) {}
            };
            const replaceMethod = (object, name, method) => {
                try {
                    Object.defineProperty(object, name, {
                        configurable: false,
                        writable: false,
                        value: method
                    });
                } catch (_) {}
            };

            // Keep Android Chrome identity consistent.
            replace(Navigator.prototype, 'platform', 'Linux armv8l');
            replace(Navigator.prototype, 'vendor', 'Google Inc.');
            replace(Navigator.prototype, 'oscpu', undefined);

            if (trusted) return;

            replace(Navigator.prototype, 'hardwareConcurrency', 8);
            replace(Navigator.prototype, 'deviceMemory', 8);
            replace(Navigator.prototype, 'plugins', []);
            replace(Navigator.prototype, 'mimeTypes', []);
            replace(Navigator.prototype, 'getBattery', undefined);
            replace(Navigator.prototype, 'connection', undefined);

            if (navigator.mediaDevices) {
                replaceMethod(navigator.mediaDevices, 'enumerateDevices', () => Promise.resolve([]));
            }
            replace(window, 'RTCPeerConnection', undefined);
            replace(window, 'webkitRTCPeerConnection', undefined);
            replace(window, 'OfflineAudioContext', undefined);
            replace(window, 'webkitOfflineAudioContext', undefined);

            if (window.HTMLCanvasElement) {
                replaceMethod(HTMLCanvasElement.prototype, 'toDataURL', () => 'data:,');
                replaceMethod(HTMLCanvasElement.prototype, 'toBlob', (callback) => {
                    if (typeof callback === 'function') callback(new Blob());
                });
            }

            replace(Navigator.prototype, 'geolocation', undefined);
            replace(window, 'Notification', undefined);
            replace(window, 'IdleDetector', undefined);
            replaceMethod(navigator, 'sendBeacon', () => false);
        })();
    """.trimIndent()
}
