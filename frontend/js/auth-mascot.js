/**
 * CodeSync Animated Mascot & Authentication State Machine
 * Clean 3D multi-frame rigging + coordinated SVG lighting & environment effects:
 *  - Login:    mascot-login.png (typing/idle) <-> mascot-login-chat.png (looking right + CodeBot floating/waving)
 *  - Register: mascot-register.png (relaxed) <-> mascot-register-wave.png (Syncy 3D wave) <-> mascot-register-robot-wave.png (CodeBot 3D wave)
 *
 * Explicit FSM States:
 *  LOGIN:    IDLE | TYPING | LOOKING_AT_ROBOT | TALKING | ROBOT_REPLYING | THINKING | SUCCESS
 *  REGISTER: IDLE | GREETING | RAISING_HAND | WAVING | ROBOT_WAVING | SMILING | SUCCESS
 */
(function (window, document) {
  'use strict';

  const LOGIN_STATES = {
    IDLE: 'IDLE',
    TYPING: 'TYPING',
    LOOKING_AT_ROBOT: 'LOOKING_AT_ROBOT',
    TALKING: 'TALKING',
    ROBOT_REPLYING: 'ROBOT_REPLYING',
    THINKING: 'THINKING',
    SUCCESS: 'SUCCESS'
  };

  const REGISTER_STATES = {
    IDLE: 'IDLE',
    GREETING: 'GREETING',
    RAISING_HAND: 'RAISING_HAND',
    WAVING: 'WAVING',
    ROBOT_WAVING: 'ROBOT_WAVING',
    SMILING: 'SMILING',
    SUCCESS: 'SUCCESS'
  };

  const FORGOT_STATES = {
    IDLE: 'IDLE',
    INITIATE_SEND: 'INITIATE_SEND',
    SENDING: 'SENDING',
    SENT: 'SENT',
    OTP_VERIFY: 'OTP_VERIFY',
    RESET_PASSWORD: 'RESET_PASSWORD',
    SUCCESS: 'SUCCESS'
  };

  const prefersReducedMotion = () =>
    window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function renderAnimatedBackground(container) {
    if (!container) return;
    container.innerHTML = `
      <div class="absolute inset-0 cosmic-grid-overlay pointer-events-none" aria-hidden="true"></div>
      <div class="absolute -top-24 -left-20 w-80 h-80 rounded-full bg-brand-600/24 blur-3xl pointer-events-none animate-aura-drift" aria-hidden="true"></div>
      <div class="absolute -bottom-24 -right-16 w-80 h-80 rounded-full bg-cyan-500/18 blur-3xl pointer-events-none animate-aura-drift" style="animation-delay: 2.5s;" aria-hidden="true"></div>
    `;
  }

  function renderFloatingParticles(container) {
    if (!container) return;
    const particles = [
      { top: '7%', left: '7%', type: 'dot', color: '#a78bfa', size: '5px', dur: '5.5s', delay: '0s' },
      { top: '11%', left: '92%', type: 'sparkle', color: '#38bdf8', size: '11px', dur: '4.2s', delay: '0.6s' },
      { top: '26%', left: '4%', type: 'symbol', text: '{ }', color: '#c4b5fd', dur: '6.8s', delay: '1.1s' },
      { top: '34%', left: '94%', type: 'dot', color: '#f472b6', size: '4px', dur: '5.1s', delay: '1.8s' },
      { top: '6%', left: '48%', type: 'sparkle', color: '#fbbf24', size: '10px', dur: '4.8s', delay: '0.4s' },
      { top: '88%', left: '93%', type: 'symbol', text: '=>', color: '#67e8f9', dur: '6.4s', delay: '2.2s' },
      { top: '91%', left: '7%', type: 'dot', color: '#c084fc', size: '5px', dur: '5.9s', delay: '1.5s' }
    ];

    container.innerHTML = particles
      .map((p) => {
        if (p.type === 'sparkle') {
          return `
            <svg class="absolute particle-sparkle pointer-events-none" aria-hidden="true"
                 style="top:${p.top}; left:${p.left}; width:${p.size}; height:${p.size}; --p-dur:${p.dur}; --p-delay:${p.delay};"
                 viewBox="0 0 24 24" fill="${p.color}">
              <path d="M12 1L14.6 9.4L23 12L14.6 14.6L12 23L9.4 14.6L1 12L9.4 9.4Z"/>
            </svg>
          `;
        }
        if (p.type === 'symbol') {
          return `
            <span class="absolute particle-item font-mono text-[10px] font-bold pointer-events-none opacity-55 floating-tech-mobile-hide"
                  aria-hidden="true"
                  style="top:${p.top}; left:${p.left}; color:${p.color}; --p-dur:${p.dur}; --p-delay:${p.delay};">
              ${p.text}
            </span>
          `;
        }
        return `
          <span class="absolute particle-item rounded-full pointer-events-none"
                aria-hidden="true"
                style="top:${p.top}; left:${p.left}; width:${p.size}; height:${p.size}; background:${p.color}; box-shadow: 0 0 8px ${p.color}; --p-dur:${p.dur}; --p-delay:${p.delay};">
          </span>
        `;
      })
      .join('');
  }

  function renderFloatingLanguageIcons(container) {
    if (!container) return;
    container.innerHTML = '';
  }

  function renderHolographicCodePanel(container, mode) {
    if (!container) return;
    if (mode === 'forgot') {
      container.innerHTML = `
        <div class="holo-panel holo-panel-desktop-only rounded-2xl p-3 w-56 text-left relative overflow-hidden" aria-hidden="true">
          <div class="absolute inset-y-0 w-16 holo-scanline pointer-events-none"></div>
          <div class="flex items-center justify-between border-b border-white/10 pb-1.5 mb-2">
            <div class="flex items-center gap-1.5">
              <span class="w-2 h-2 rounded-full bg-emerald-400 animate-pulse"></span>
              <span class="text-[10px] font-mono font-bold text-indigo-100">OtpMailer.java</span>
            </div>
            <span class="text-[8.5px] font-mono px-1.5 py-0.5 rounded bg-cyan-500/20 text-cyan-200 border border-cyan-400/30">SMTP TLS</span>
          </div>
          <div class="font-mono text-[9.5px] leading-relaxed text-slate-200 space-y-0.5">
            <div><span class="text-purple-300">smtp.sendOtp</span>(<span class="text-emerald-300">userEmail</span>);</div>
            <div class="holo-active-line"><span class="text-cyan-300">verifyHash</span>(otp, <span class="text-amber-300">10m</span>);</div>
            <div><span class="text-indigo-200">mailConfirm</span>(<span class="text-pink-300">Instant.now()</span>);<span class="inline-block w-1.5 h-3 bg-cyan-400 ml-0.5 align-middle holo-cursor"></span></div>
          </div>
        </div>
      `;
      return;
    }
    if (mode === 'register') {
      container.innerHTML = `
        <div class="holo-panel holo-panel-desktop-only rounded-2xl p-3 w-52 text-left relative overflow-hidden" aria-hidden="true">
          <div class="absolute inset-y-0 w-16 holo-scanline pointer-events-none"></div>
          <div class="flex items-center justify-between border-b border-white/10 pb-1.5 mb-2">
            <div class="flex items-center gap-1.5">
              <span class="w-2 h-2 rounded-full bg-emerald-400 animate-pulse"></span>
              <span class="text-[10px] font-mono font-bold text-indigo-100">onboarding.json</span>
            </div>
            <span class="text-[9px] font-mono px-1.5 py-0.5 rounded bg-brand-600/40 text-purple-200 border border-purple-400/30">READY</span>
          </div>
          <div class="font-mono text-[9.5px] leading-relaxed text-indigo-100 space-y-0.5">
            <div><span class="text-purple-300">"workspace"</span>: <span class="text-emerald-300">"Java 21 Cloud"</span>,</div>
            <div class="holo-active-line"><span class="text-purple-300">"aiCopilot"</span>: <span class="text-cyan-300">true</span>,</div>
            <div><span class="text-purple-300">"crdtSync"</span>: <span class="text-amber-300">"live-multi"</span><span class="inline-block w-1.5 h-3 bg-cyan-400 ml-0.5 align-middle holo-cursor"></span></div>
          </div>
        </div>
      `;
      return;
    }

    container.innerHTML = `
      <div class="holo-panel holo-panel-desktop-only rounded-2xl p-3 w-56 text-left relative overflow-hidden" aria-hidden="true">
        <div class="absolute inset-y-0 w-16 holo-scanline pointer-events-none"></div>
        <div class="flex items-center justify-between border-b border-white/10 pb-1.5 mb-2">
          <div class="flex items-center gap-1">
            <span class="w-2 h-2 rounded-full bg-rose-400"></span>
            <span class="w-2 h-2 rounded-full bg-amber-400"></span>
            <span class="w-2 h-2 rounded-full bg-emerald-400"></span>
            <span class="text-[10px] font-mono text-indigo-200 ml-1">SyncEngine.java</span>
          </div>
          <span class="text-[8.5px] font-mono text-emerald-300 bg-emerald-500/20 px-1.5 py-0.5 rounded">JDK 21</span>
        </div>
        <div class="font-mono text-[9.5px] leading-relaxed text-slate-200 space-y-0.5">
          <div><span class="text-purple-300">public void</span> <span class="text-cyan-300">syncRoom</span>() {</div>
          <div class="pl-2 holo-active-line"><span class="text-indigo-200">crdt.merge(peerDelta);</span></div>
          <div class="pl-2"><span class="text-emerald-300">sandbox.runAsync();</span><span class="inline-block w-1.5 h-3 bg-brand-400 ml-0.5 align-middle holo-cursor"></span></div>
          <div>}</div>
        </div>
      </div>
    `;
  }

  function buildOrbitSvg() {
    return `
      <svg class="absolute inset-0 w-full h-full pointer-events-none" viewBox="0 0 1024 682" fill="none" aria-hidden="true">
        <defs>
          <linearGradient id="orbitGradOuter" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="#9B6DFB" stop-opacity="0.55"/>
            <stop offset="50%" stop-color="#38BDF8" stop-opacity="0.6"/>
            <stop offset="100%" stop-color="#EC4899" stop-opacity="0.4"/>
          </linearGradient>
          <linearGradient id="orbitGradInner" x1="100%" y1="0%" x2="0%" y2="100%">
            <stop offset="0%" stop-color="#38BDF8" stop-opacity="0.45"/>
            <stop offset="100%" stop-color="#8B5CF6" stop-opacity="0.15"/>
          </linearGradient>
        </defs>
        <g class="orbit-ring-cw">
          <ellipse cx="512" cy="312" rx="430" ry="215" stroke="url(#orbitGradOuter)" stroke-width="1.8" stroke-dasharray="10 14" class="orbit-pulse-stroke"/>
          <circle cx="942" cy="312" r="5" fill="#38BDF8"/>
          <circle cx="82" cy="312" r="4.5" fill="#C084FC"/>
        </g>
        <g class="orbit-ring-ccw">
          <ellipse cx="512" cy="322" rx="355" ry="172" stroke="url(#orbitGradInner)" stroke-width="1.4" stroke-dasharray="6 16"/>
          <circle cx="512" cy="150" r="4" fill="#F472B6"/>
          <circle cx="512" cy="494" r="4" fill="#67E8F9"/>
        </g>
      </svg>
    `;
  }

  function buildLoginRigSvg() {
    return `
      <svg class="mascot-rig-overlay" viewBox="0 0 1024 682" fill="none" aria-hidden="true">
        <defs>
          <radialGradient id="laptopGlowGrad" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#9B6DFB" stop-opacity="0.46"/>
            <stop offset="100%" stop-color="#7138F5" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="robotAuraGrad" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#38BDF8" stop-opacity="0.38"/>
            <stop offset="100%" stop-color="#6366F1" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="iconGlowHalo" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#A78BFA" stop-opacity="0.52"/>
            <stop offset="100%" stop-color="#A78BFA" stop-opacity="0"/>
          </radialGradient>
        </defs>

        <!-- Shimmer Halos Behind Artwork's Own Orbit Icons -->
        <circle class="orbit-icon-halo" cx="235" cy="195" r="36" fill="url(#iconGlowHalo)" style="animation-delay:0s"/>
        <circle class="orbit-icon-halo" cx="352" cy="94" r="36" fill="url(#iconGlowHalo)" style="animation-delay:0.8s"/>
        <circle class="orbit-icon-halo" cx="548" cy="74" r="36" fill="url(#iconGlowHalo)" style="animation-delay:1.6s"/>
        <circle class="orbit-icon-halo" cx="696" cy="112" r="36" fill="url(#iconGlowHalo)" style="animation-delay:2.4s"/>
        <circle class="orbit-icon-halo" cx="792" cy="192" r="36" fill="url(#iconGlowHalo)" style="animation-delay:3.2s"/>

        <!-- Exact-Calibrated Eyelid Blinks (482,239 & 514,248) & Privacy Glint -->
        <ellipse class="mascot-eyelid" cx="482" cy="239" rx="9" ry="7.5" fill="#EDA880"/>
        <ellipse class="mascot-eyelid" cx="514" cy="248" rx="8.5" ry="7" fill="#EDA880"/>

        <g class="glasses-privacy-glint">
          <circle cx="482" cy="240" r="16" fill="#7138F5" fill-opacity="0.32" stroke="#C4B5FD" stroke-width="1.4"/>
          <circle cx="514" cy="248" r="14" fill="#7138F5" fill-opacity="0.32" stroke="#C4B5FD" stroke-width="1.4"/>
        </g>

        <!-- Ambient Screen Glow & Typing Sparks -->
        <ellipse class="laptop-aura-glow" cx="585" cy="405" rx="110" ry="68" fill="url(#laptopGlowGrad)"/>
        <text class="typing-spark-1" x="458" y="405" fill="#67E8F9" font-size="13" font-family="Fira Code, monospace" font-weight="700">{ }</text>
        <text class="typing-spark-2" x="492" y="398" fill="#DDD6FE" font-size="13" font-family="Fira Code, monospace" font-weight="700">&lt;/&gt;</text>

        <!-- Mug Steam & Cat Zzz -->
        <path class="steam-wisp-1" d="M348 505C344 494 354 486 349 475" stroke="#E9D5FF" stroke-width="2.2" stroke-linecap="round"/>
        <path class="steam-wisp-2" d="M358 504C362 493 352 484 357 473" stroke="#C4B5FD" stroke-width="1.8" stroke-linecap="round"/>
        <text class="cat-zzz-1" x="835" y="492" fill="#E9D5FF" font-size="15" font-weight="800" font-family="Inter, sans-serif">z</text>
        <text class="cat-zzz-2" x="852" y="476" fill="#C4B5FD" font-size="17" font-weight="800" font-family="Inter, sans-serif">Z</text>

        <!-- CodeBot Ambient Backlight Halo (No floating detached arms or double-eyes) -->
        <circle class="robot-ambient-aura" cx="778" cy="296" r="76" fill="url(#robotAuraGrad)"/>
      </svg>
    `;
  }

  function buildRegisterRigSvg() {
    return `
      <svg class="mascot-rig-overlay" viewBox="0 0 1024 682" fill="none" aria-hidden="true">
        <defs>
          <radialGradient id="regRobotAura" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#38BDF8" stop-opacity="0.42"/>
            <stop offset="100%" stop-color="#7138F5" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="checklistGlowGrad" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#67E8F9" stop-opacity="0.45"/>
            <stop offset="100%" stop-color="#67E8F9" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="regIconGlow" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#A78BFA" stop-opacity="0.52"/>
            <stop offset="100%" stop-color="#A78BFA" stop-opacity="0"/>
          </radialGradient>
        </defs>

        <!-- Shimmer Halos Behind Artwork's Floating Icons -->
        <circle class="orbit-icon-halo" cx="145" cy="176" r="34" fill="url(#regIconGlow)" style="animation-delay:0s"/>
        <circle class="orbit-icon-halo" cx="215" cy="108" r="34" fill="url(#regIconGlow)" style="animation-delay:0.8s"/>
        <circle class="orbit-icon-halo" cx="318" cy="78" r="34" fill="url(#regIconGlow)" style="animation-delay:1.6s"/>
        <circle class="orbit-icon-halo" cx="440" cy="76" r="34" fill="url(#regIconGlow)" style="animation-delay:2.4s"/>
        <circle class="orbit-icon-halo" cx="548" cy="108" r="34" fill="url(#regIconGlow)" style="animation-delay:3.2s"/>
        <circle class="orbit-icon-halo" cx="608" cy="175" r="34" fill="url(#regIconGlow)" style="animation-delay:4s"/>

        <!-- Exact Syncy Blink Eyelids (310,214 & 340,210) & Privacy Glint -->
        <ellipse class="mascot-eyelid" cx="310" cy="214" rx="8.5" ry="6.5" fill="#E9AC8B"/>
        <ellipse class="mascot-eyelid" cx="340" cy="210" rx="8" ry="6.5" fill="#E9AC8B"/>

        <g class="glasses-privacy-glint">
          <circle cx="310" cy="214" r="13.5" fill="#7138F5" fill-opacity="0.32" stroke="#C4B5FD" stroke-width="1.4"/>
          <circle cx="340" cy="210" r="12.5" fill="#7138F5" fill-opacity="0.32" stroke="#C4B5FD" stroke-width="1.4"/>
        </g>

        <!-- Cheerful sparkle arcs near Syncy's raised 3D waving hand -->
        <g class="wave-joy-arcs">
          <path d="M442 128C436 116 439 104 447 97" stroke="#FDE047" stroke-width="3" stroke-linecap="round"/>
          <path d="M518 110C526 116 530 128 527 139" stroke="#67E8F9" stroke-width="3" stroke-linecap="round"/>
        </g>

        <!-- Mug Steam & Cat Zzz -->
        <path class="steam-wisp-1" d="M242 505C239 494 247 486 243 474" stroke="#E9D5FF" stroke-width="2.2" stroke-linecap="round"/>
        <path class="steam-wisp-2" d="M253 503C256 492 248 484 252 473" stroke="#C4B5FD" stroke-width="1.8" stroke-linecap="round"/>
        <text class="cat-zzz-1" x="850" y="485" fill="#E9D5FF" font-size="15" font-weight="800" font-family="Inter, sans-serif">z</text>
        <text class="cat-zzz-2" x="867" y="468" fill="#C4B5FD" font-size="17" font-weight="800" font-family="Inter, sans-serif">Z</text>

        <!-- CodeBot Ambient Backlight & Checklist Soft Halo -->
        <circle class="robot-ambient-aura" cx="742" cy="256" r="78" fill="url(#regRobotAura)"/>
        <ellipse class="robot-checklist-aura" cx="630" cy="300" rx="56" ry="66" fill="url(#checklistGlowGrad)"/>
      </svg>
    `;
  }

  function buildForgotRigSvg() {
    return `
      <svg class="mascot-rig-overlay" viewBox="0 0 1024 682" fill="none" aria-hidden="true">
        <defs>
          <radialGradient id="forgotRobotAura" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#38BDF8" stop-opacity="0.42"/>
            <stop offset="100%" stop-color="#7138F5" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="forgotEnvAura" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#FACC15" stop-opacity="0.34"/>
            <stop offset="60%" stop-color="#8B5CF6" stop-opacity="0.22"/>
            <stop offset="100%" stop-color="#7138F5" stop-opacity="0"/>
          </radialGradient>
          <radialGradient id="forgotIconGlow" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stop-color="#A78BFA" stop-opacity="0.5"/>
            <stop offset="100%" stop-color="#A78BFA" stop-opacity="0"/>
          </radialGradient>
        </defs>

        <!-- Floating Outline Envelope Shimmer Halos -->
        <circle class="orbit-icon-halo" cx="106" cy="248" r="34" fill="url(#forgotIconGlow)" style="animation-delay:0s"/>
        <circle class="orbit-icon-halo" cx="322" cy="118" r="34" fill="url(#forgotIconGlow)" style="animation-delay:1s"/>
        <circle class="orbit-icon-halo" cx="938" cy="266" r="34" fill="url(#forgotIconGlow)" style="animation-delay:2s"/>

        <!-- Center Envelope Halo Pulse (Visible during Sending/Sent frames) -->
        <ellipse class="forgot-envelope-aura" cx="566" cy="202" rx="118" ry="88" fill="url(#forgotEnvAura)"/>

        <!-- Calibrated Syncy Eyelids (295,222 & 335,214) & Privacy Glint -->
        <ellipse class="mascot-eyelid" cx="295" cy="222" rx="9" ry="7" fill="#E9AC8B"/>
        <ellipse class="mascot-eyelid" cx="335" cy="214" rx="8.5" ry="6.5" fill="#E9AC8B"/>

        <g class="glasses-privacy-glint">
          <circle cx="295" cy="222" r="14.5" fill="#7138F5" fill-opacity="0.34" stroke="#C4B5FD" stroke-width="1.5"/>
          <circle cx="335" cy="214" r="13.5" fill="#7138F5" fill-opacity="0.34" stroke="#C4B5FD" stroke-width="1.5"/>
        </g>

        <!-- Laptop Glow, Mug Steam & Cat Zzz -->
        <ellipse class="laptop-aura-glow" cx="465" cy="396" rx="100" ry="60" fill="url(#forgotIconGlow)"/>
        <path class="steam-wisp-1" d="M214 504C211 493 219 485 215 473" stroke="#E9D5FF" stroke-width="2.2" stroke-linecap="round"/>
        <path class="steam-wisp-2" d="M225 502C228 491 220 483 224 472" stroke="#C4B5FD" stroke-width="1.8" stroke-linecap="round"/>
        <text class="cat-zzz-1" x="862" y="486" fill="#E9D5FF" font-size="15" font-weight="800" font-family="Inter, sans-serif">z</text>
        <text class="cat-zzz-2" x="879" y="470" fill="#C4B5FD" font-size="17" font-weight="800" font-family="Inter, sans-serif">Z</text>

        <!-- CodeBot Aura -->
        <circle class="robot-ambient-aura" cx="826" cy="228" r="76" fill="url(#forgotRobotAura)"/>
      </svg>
    `;
  }

  function buildForgotMailWidget() {
    return `
      <div id="cs-forgot-mail-widget" class="forgot-mail-widget" aria-hidden="true">
        <div class="flex items-center gap-2 mb-1.5">
          <span id="cs-mail-widget-icon" class="inline-flex items-center justify-center w-6 h-6 rounded-lg bg-brand-600/70 border border-purple-300/40 text-white text-xs shrink-0">✉️</span>
          <div class="min-w-0">
            <div id="cs-mail-widget-title" class="text-[11px] sm:text-xs font-bold text-white leading-tight truncate">Sending Mail...</div>
            <div id="cs-mail-widget-sub" class="text-[9.5px] text-purple-200/85 leading-tight truncate">Preparing verification OTP</div>
          </div>
        </div>
        <div class="forgot-mail-progress-track">
          <div id="cs-mail-widget-bar" class="forgot-mail-progress-fill"></div>
        </div>
      </div>
    `;
  }

  class SpeechBubbleController {
    constructor(layerEl, mode) {
      this.layerEl = layerEl;
      this.mode = mode;
      this.hideTimer = null;
      this.initElements();
    }

    initElements() {
      if (!this.layerEl) return;
      this.layerEl.innerHTML = `
        <div id="cs-bubble-programmer" class="speech-bubble speech-bubble--programmer"
             style="top: 0%; left: 3%;">
          <div class="speech-bubble-tag"><span>👨‍💻 Syncy</span></div>
          <div class="cs-bubble-text"></div>
        </div>
        <div id="cs-bubble-robot" class="speech-bubble speech-bubble--robot"
             style="top: 2%; right: 3%;">
          <div class="speech-bubble-tag"><span>🤖 CodeBot AI</span></div>
          <div class="cs-bubble-text"></div>
        </div>
      `;
      this.progEl = this.layerEl.querySelector('#cs-bubble-programmer');
      this.robotEl = this.layerEl.querySelector('#cs-bubble-robot');
    }

    show(speaker, text, autoHideMs = 3400) {
      if (!this.progEl || !this.robotEl) return;
      clearTimeout(this.hideTimer);

      const target = speaker === 'robot' ? this.robotEl : this.progEl;
      const other = speaker === 'robot' ? this.progEl : this.robotEl;

      other.classList.remove('is-visible');
      const textNode = target.querySelector('.cs-bubble-text');
      if (textNode) textNode.textContent = text;

      requestAnimationFrame(() => target.classList.add('is-visible'));

      if (autoHideMs > 0) {
        this.hideTimer = setTimeout(() => {
          target.classList.remove('is-visible');
        }, autoHideMs);
      }
    }

    destroy() {
      clearTimeout(this.hideTimer);
    }
  }

  function triggerSuccessCelebration(stageContainer, message) {
    if (!stageContainer) return;
    const colors = ['#7138F5', '#38BDF8', '#EC4899', '#34D399', '#FACC15', '#A78BFA'];

    if (!prefersReducedMotion()) {
      for (let i = 0; i < 24; i++) {
        const piece = document.createElement('span');
        piece.className = 'confetti-piece';
        const angle = (Math.PI * 2 * i) / 24;
        const dist = 50 + Math.random() * 110;
        piece.style.left = `${44 + (Math.random() * 16 - 8)}%`;
        piece.style.top = `${36 + (Math.random() * 12 - 6)}%`;
        piece.style.backgroundColor = colors[i % colors.length];
        piece.style.setProperty('--cx', `${(Math.cos(angle) * dist).toFixed(0)}px`);
        piece.style.setProperty('--cy', `${(Math.sin(angle) * dist + 60).toFixed(0)}px`);
        piece.style.setProperty('--cr', `${Math.floor(Math.random() * 540 - 270)}deg`);
        stageContainer.appendChild(piece);
        setTimeout(() => piece.remove(), 1600);
      }
    }

    let badge = stageContainer.querySelector('.success-welcome-pill');
    if (!badge) {
      badge = document.createElement('div');
      badge.className =
        'success-welcome-pill absolute bottom-2 left-1/2 z-40 px-4 py-2 rounded-full bg-emerald-500/95 text-white text-xs font-bold shadow-lg shadow-emerald-500/35 border border-emerald-200/60 flex items-center gap-2 whitespace-nowrap';
      stageContainer.appendChild(badge);
    }
    badge.innerHTML = `<span class="w-2 h-2 rounded-full bg-white animate-ping"></span><span>${message || 'Welcome to CodeSync! Workspace ready.'}</span>`;
    requestAnimationFrame(() => badge.classList.add('is-active'));
  }

  class CharacterStateMachine {
    constructor(mode, stageEl, statusBadgeEl, bubbles) {
      this.mode = mode;
      this.stageEl = stageEl;
      this.statusBadgeEl = statusBadgeEl;
      this.bubbles = bubbles;
      this.currentState =
        mode === 'register'
          ? REGISTER_STATES.IDLE
          : mode === 'forgot'
            ? FORGOT_STATES.IDLE
            : LOGIN_STATES.IDLE;
      this.timers = [];
      this.pausedByInteraction = false;
      this.lockedFinal = false;
    }

    clearScheduled() {
      while (this.timers.length) clearTimeout(this.timers.pop());
    }

    schedule(fn, ms) {
      const id = setTimeout(fn, ms);
      this.timers.push(id);
      return id;
    }

    transitionTo(state, bubbleSpeaker = null, bubbleText = null, badgeLabel = null) {
      if (this.lockedFinal && state !== LOGIN_STATES.SUCCESS && state !== REGISTER_STATES.SUCCESS && state !== FORGOT_STATES.SUCCESS) {
        return;
      }
      this.currentState = state;
      if (this.stageEl) this.stageEl.setAttribute('data-fsm-state', state);
      if (this.statusBadgeEl) this.statusBadgeEl.textContent = badgeLabel || this.formatBadge(state);
      if (this.mode === 'forgot') this.syncMailWidget(state);
      if (bubbleSpeaker && bubbleText) this.bubbles.show(bubbleSpeaker, bubbleText, 3100);
    }

    syncMailWidget(state) {
      if (!this.stageEl) return;
      const iconEl = this.stageEl.querySelector('#cs-mail-widget-icon');
      const titleEl = this.stageEl.querySelector('#cs-mail-widget-title');
      const subEl = this.stageEl.querySelector('#cs-mail-widget-sub');
      if (!titleEl || !subEl || !iconEl) return;

      const copy = {
        INITIATE_SEND: ['✉️', 'Preparing OTP...', 'Encrypting 6-digit verification code'],
        SENDING: ['🚀', 'Sending Mail...', 'Dispatching via Google SMTP TLS'],
        SENT: ['✅', 'Mail Sent!', 'Check your inbox for the 6-digit OTP'],
        OTP_VERIFY: ['🔐', 'Verify OTP Code', 'Enter the 6-digit code from email'],
        RESET_PASSWORD: ['🛡️', 'Updating Password...', 'Securing your account & mailing receipt'],
        SUCCESS: ['🎉', 'Password Updated!', 'Timestamped confirmation mail sent']
      };
      const [icon, title, sub] = copy[state] || ['✉️', 'CodeSync Mailer', 'Ready when you are'];
      iconEl.textContent = icon;
      titleEl.textContent = title;
      subEl.textContent = sub;
    }

    formatBadge(state) {
      if (this.mode === 'forgot') {
        const forgotLabels = {
          IDLE: 'Syncy & CodeBot: Ready to Recover',
          INITIATE_SEND: 'Syncy: Requesting OTP...',
          SENDING: 'Mailer: Sending Mail via SMTP...',
          SENT: 'Mail Sent! Check Inbox ✉️',
          OTP_VERIFY: 'CodeBot: Verifying 6-Digit OTP',
          RESET_PASSWORD: 'Security: Updating Credentials...',
          SUCCESS: 'Done! Confirmation Mail Sent ✓'
        };
        return forgotLabels[state] || state;
      }
      const labels = {
        IDLE: this.mode === 'register' ? 'Syncy: Relaxed • Ready' : 'Syncy: Ready • CodeBot: Idle',
        TYPING: 'Syncy: Coding • Live Sync',
        LOOKING_AT_ROBOT: 'Syncy & CodeBot: Syncing',
        TALKING: 'Syncy: Chatting...',
        ROBOT_REPLYING: 'CodeBot: Responding 🤖',
        THINKING: 'Syncy & CodeBot: Focusing',
        GREETING: 'Syncy: Greeting Visitor',
        RAISING_HAND: 'Syncy: Raising Hand',
        WAVING: 'Syncy: Waving Hello 👋',
        ROBOT_WAVING: 'CodeBot: Welcoming 👋',
        SMILING: 'Team: Ready for You!',
        SUCCESS: 'Success! Workspace Ready'
      };
      return labels[state] || state;
    }

    startStoryboard() {
      this.clearScheduled();
      if (this.mode === 'login') this.runLoginLoop(0);
      else if (this.mode === 'register') this.runRegisterLoop();
      else this.runForgotLoop();
    }

    runForgotLoop() {
      if (this.pausedByInteraction || this.lockedFinal) return;

      this.transitionTo(FORGOT_STATES.IDLE);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(FORGOT_STATES.INITIATE_SEND, 'programmer', "Let's send your recovery OTP!");
        }
      }, 1100);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(FORGOT_STATES.SENDING, 'robot', 'Connecting to Google SMTP TLS...');
        }
      }, 2400);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(FORGOT_STATES.SENT, 'programmer', 'Mail Sent! Ready for your email!');
        }
      }, 5200);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(FORGOT_STATES.IDLE);
        }
      }, 8100);
      this.schedule(() => this.runForgotLoop(), 9500);
    }

    runLoginLoop(cycleIdx) {
      if (this.pausedByInteraction || this.lockedFinal) return;
      const conversations = [
        ["Let's build something amazing!", "I'm ready to help! 🤖"],
        ['Can you optimize this code?', 'On it! Analyzing your project...'],
        ['Looks good!', 'Mission accomplished!']
      ];
      const [progLine, botLine] = conversations[cycleIdx % conversations.length];

      this.transitionTo(LOGIN_STATES.TYPING);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(LOGIN_STATES.LOOKING_AT_ROBOT);
      }, 2100);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(LOGIN_STATES.TALKING, 'programmer', progLine);
      }, 2900);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(LOGIN_STATES.ROBOT_REPLYING, 'robot', botLine);
      }, 6100);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(LOGIN_STATES.TYPING);
      }, 9400);
      this.schedule(() => this.runLoginLoop(cycleIdx + 1), 11500);
    }

    runRegisterLoop() {
      if (this.pausedByInteraction || this.lockedFinal) return;

      this.transitionTo(REGISTER_STATES.IDLE);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(REGISTER_STATES.RAISING_HAND);
      }, 650);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(REGISTER_STATES.WAVING, 'programmer', 'Hey! Welcome to CodeSync!');
        }
      }, 1200);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) {
          this.transitionTo(REGISTER_STATES.ROBOT_WAVING, 'robot', 'Hello, future developer! 👋');
        }
      }, 4300);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(REGISTER_STATES.SMILING);
      }, 7600);
      this.schedule(() => {
        if (!this.pausedByInteraction && !this.lockedFinal) this.transitionTo(REGISTER_STATES.IDLE);
      }, 9200);
      this.schedule(() => this.runRegisterLoop(), 11800);
    }

    interact(state, speaker, text, focusTag = '') {
      if (this.lockedFinal) return;
      this.pausedByInteraction = true;
      this.clearScheduled();
      if (this.stageEl) {
        if (focusTag) this.stageEl.setAttribute('data-form-focus', focusTag);
        else this.stageEl.removeAttribute('data-form-focus');
      }
      this.transitionTo(state, speaker, text);
    }

    resumeLoop() {
      if (this.lockedFinal) return;
      this.pausedByInteraction = false;
      if (this.stageEl) this.stageEl.removeAttribute('data-form-focus');
      this.clearScheduled();
      this.schedule(() => this.startStoryboard(), 450);
    }

    destroy() {
      this.clearScheduled();
    }
  }

  function mount(options) {
    const mode =
      options.mode === 'register'
        ? 'register'
        : options.mode === 'forgot'
          ? 'forgot'
          : 'login';
    const root = options.root;
    if (!root) return null;

    const bgSlot = root.querySelector('[data-auth-slot="background"]');
    const particlesSlot = root.querySelector('[data-auth-slot="particles"]');
    const iconsSlot = root.querySelector('[data-auth-slot="lang-icons"]');
    const holoSlot = root.querySelector('[data-auth-slot="holo-panel"]');
    const stageEl = root.querySelector('[data-auth-slot="mascot-stage"]');
    const stateBadgeEl = root.querySelector('[data-auth-slot="state-badge"]');

    renderAnimatedBackground(bgSlot);
    renderFloatingParticles(particlesSlot);
    renderFloatingLanguageIcons(iconsSlot);
    renderHolographicCodePanel(holoSlot, mode);

    if (stageEl) {
      stageEl.setAttribute(
        'data-fsm-state',
        mode === 'register'
          ? REGISTER_STATES.IDLE
          : mode === 'forgot'
            ? FORGOT_STATES.IDLE
            : LOGIN_STATES.IDLE
      );
      const artworkHtml =
        mode === 'forgot'
          ? `
            <img src="assets/mascot-forgot-idle.png"
                 alt="Syncy at CodeSync laptop with CodeBot ready to send OTP"
                 class="mascot-artwork mascot-artwork--register" />
            <img src="assets/mascot-forgot-send.png"
                 alt="Syncy pointing at emerging email envelope with excited CodeBot"
                 class="mascot-artwork mascot-artwork--register mascot-artwork-forgot-send-layer" />
            <img src="assets/mascot-forgot-sent.png"
                 alt="Syncy celebrating mail sent with CodeBot"
                 class="mascot-artwork mascot-artwork--register mascot-artwork-forgot-sent-layer" />
          `
          : mode === 'register'
            ? `
            <img src="assets/mascot-register.png"
                 alt="Syncy relaxing on sofa beside CodeBot"
                 class="mascot-artwork mascot-artwork--register" />
            <img src="assets/mascot-register-wave.png"
                 alt="Syncy waving hello beside CodeBot"
                 class="mascot-artwork mascot-artwork--register mascot-artwork-wave-layer" />
            <img src="assets/mascot-register-robot-wave.png"
                 alt="CodeBot waving warmly beside Syncy"
                 class="mascot-artwork mascot-artwork--register mascot-artwork-robot-wave-layer" />
          `
            : `
            <img src="assets/mascot-login.png"
                 alt="Syncy coding at CodeSync laptop with CodeBot"
                 class="mascot-artwork" />
            <img src="assets/mascot-login-chat.png"
                 alt="Syncy chatting with waving CodeBot"
                 class="mascot-artwork mascot-artwork-chat-layer" />
          `;

      const rigSvg =
        mode === 'forgot'
          ? buildForgotRigSvg()
          : mode === 'register'
            ? buildRegisterRigSvg()
            : buildLoginRigSvg();

      stageEl.innerHTML = `
        ${buildOrbitSvg()}
        <div class="mascot-scene-wrapper">
          ${artworkHtml}
          ${rigSvg}
          ${mode === 'forgot' ? buildForgotMailWidget() : ''}
        </div>
        <div class="speech-bubble-layer"></div>
      `;
    }

    const bubbleLayer = stageEl ? stageEl.querySelector('.speech-bubble-layer') : null;
    const bubbles = new SpeechBubbleController(bubbleLayer, mode);
    const fsm = new CharacterStateMachine(mode, stageEl, stateBadgeEl, bubbles);
    fsm.startStoryboard();

    const cleanupCallbacks = [];
    const bindInput = (el, eventName, handler) => {
      if (!el) return;
      el.addEventListener(eventName, handler);
      cleanupCallbacks.push(() => el.removeEventListener(eventName, handler));
    };

    const bindings = options.formBindings || {};
    if (mode === 'forgot') {
      bindInput(bindings.email, 'focus', () => {
        fsm.interact(FORGOT_STATES.INITIATE_SEND, 'programmer', "Enter your registered email — I'll dispatch the OTP!", 'email');
      });
      bindInput(bindings.otp, 'focus', () => {
        fsm.interact(FORGOT_STATES.OTP_VERIFY, 'robot', 'Enter the 6-digit OTP we just mailed you!', 'otp');
      });
      bindInput(bindings.newPassword, 'focus', () => {
        fsm.interact(FORGOT_STATES.RESET_PASSWORD, 'robot', 'Choose a strong new password — keeping it encrypted!', 'password');
      });
      bindInput(bindings.confirmPassword, 'focus', () => {
        fsm.interact(FORGOT_STATES.RESET_PASSWORD, 'programmer', "Almost done! Confirm matching password & we'll email confirmation.", 'confirm');
      });
    } else if (mode === 'login') {
      bindInput(bindings.email, 'focus', () => {
        fsm.interact(LOGIN_STATES.THINKING, 'programmer', 'Signing in — loading your workspace!', 'email');
      });
      bindInput(bindings.email, 'blur', () => fsm.resumeLoop());

      bindInput(bindings.password, 'focus', () => {
        fsm.interact(LOGIN_STATES.ROBOT_REPLYING, 'robot', 'Privacy shield active — credentials encrypted!', 'password');
      });
      bindInput(bindings.password, 'blur', () => fsm.resumeLoop());
    } else {
      bindInput(bindings.fullName, 'focus', () => {
        fsm.interact(REGISTER_STATES.WAVING, 'programmer', 'Nice to meet you! Welcome aboard!', 'name');
      });
      bindInput(bindings.fullName, 'blur', () => fsm.resumeLoop());

      bindInput(bindings.email, 'focus', () => {
        fsm.interact(REGISTER_STATES.SMILING, 'programmer', "We'll set up your developer profile!", 'email');
      });
      bindInput(bindings.email, 'blur', () => fsm.resumeLoop());

      bindInput(bindings.password, 'focus', () => {
        fsm.interact(REGISTER_STATES.ROBOT_WAVING, 'robot', 'Strong password = secure cloud sandbox!', 'password');
      });
      bindInput(bindings.password, 'blur', () => fsm.resumeLoop());

      bindInput(bindings.confirmPassword, 'focus', () => {
        fsm.interact(REGISTER_STATES.ROBOT_WAVING, 'robot', 'Checking password match on my list!', 'confirm');
      });
      bindInput(bindings.confirmPassword, 'blur', () => fsm.resumeLoop());
    }

    const onUnload = () => controller.destroy();
    window.addEventListener('beforeunload', onUnload);

    const controller = {
      STATES:
        mode === 'register'
          ? REGISTER_STATES
          : mode === 'forgot'
            ? FORGOT_STATES
            : LOGIN_STATES,
      getState: () => fsm.currentState,
      transitionTo: (state, speaker, text, badgeLabel) => fsm.interact(state, speaker, text, '', badgeLabel),
      triggerWave() {
        if (mode === 'register') {
          fsm.interact(REGISTER_STATES.WAVING, 'programmer', 'Hey! Welcome to CodeSync!');
          fsm.schedule(() => fsm.resumeLoop(), 2800);
        }
      },
      onSendingMail() {
        if (mode === 'forgot') {
          fsm.interact(FORGOT_STATES.SENDING, 'robot', 'Sending your 6-digit OTP email via Google SMTP...');
        }
      },
      onMailSent() {
        if (mode === 'forgot') {
          fsm.interact(FORGOT_STATES.SENT, 'programmer', 'Mail Sent! Enter your 6-digit OTP to continue! ✉️');
        }
      },
      onResettingPassword() {
        if (mode === 'forgot') {
          fsm.interact(FORGOT_STATES.RESET_PASSWORD, 'robot', 'Updating password & sending confirmation timestamp mail...');
        }
      },
      onSubmitting() {
        if (mode === 'forgot') {
          fsm.interact(FORGOT_STATES.SENDING, 'robot', 'Processing your secure request...');
          return;
        }
        fsm.interact(
          mode === 'register' ? REGISTER_STATES.ROBOT_WAVING : LOGIN_STATES.THINKING,
          mode === 'register' ? 'robot' : 'programmer',
          mode === 'register' ? 'Creating your CodeSync workspace...' : 'Compiling workspace & authenticating...'
        );
      },
      onError(msg) {
        fsm.pausedByInteraction = false;
        fsm.transitionTo(
          mode === 'register'
            ? REGISTER_STATES.IDLE
            : mode === 'forgot'
              ? FORGOT_STATES.IDLE
              : LOGIN_STATES.LOOKING_AT_ROBOT,
          'robot',
          msg || 'Let’s double-check those details!'
        );
        if (mode !== 'forgot') {
          fsm.schedule(() => fsm.resumeLoop(), 2500);
        }
      },
      onSuccess(customMessage) {
        fsm.lockedFinal = true;
        fsm.clearScheduled();
        if (mode === 'register') {
          fsm.transitionTo(REGISTER_STATES.SUCCESS, 'programmer', 'Woohoo! Welcome to CodeSync! 🎉');
        } else if (mode === 'forgot') {
          fsm.transitionTo(FORGOT_STATES.SUCCESS, 'programmer', 'Password updated! Security confirmation email sent! 🎉');
        } else {
          fsm.transitionTo(LOGIN_STATES.SUCCESS, 'robot', 'Access granted! Launching IDE...');
        }
        triggerSuccessCelebration(stageEl, customMessage);
      },
      destroy() {
        fsm.destroy();
        bubbles.destroy();
        cleanupCallbacks.forEach((fn) => fn());
        window.removeEventListener('beforeunload', onUnload);
      }
    };

    return controller;
  }

  window.CodeSyncAuthMascot = {
    mount,
    LOGIN_STATES,
    REGISTER_STATES,
    FORGOT_STATES
  };
})(window, document);
