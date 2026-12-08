import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import {
  ADVENTURE_CONTEXTS,
  CAPTURE_MODES,
  ConnectionTopology,
  LINKS,
  Locale,
  SCENE_BEATS,
  TOPOLOGY_INFO,
} from './config/content';
import { AdventureMountId } from './components/3d/AdventureMountModels';
import {
  computeDeviceState,
  INITIAL_OVERRIDES,
  InteractiveOverrides,
} from './state/RecordingState';
import { ProductScene } from './components/3d/ProductScene';
import { GPSTelemetry } from './components/ui/GPSTelemetry';
import { WatchBezelInteraction } from './components/ui/WatchBezelInteraction';
import { AdventureSequence } from './components/ui/AdventureSequence';
import { PostExperienceSections } from './components/ui/PostExperienceSections';

gsap.registerPlugin(ScrollTrigger);

function detectWebGL(): boolean {
  try {
    const canvas = document.createElement('canvas');
    return !!(
      window.WebGLRenderingContext &&
      (canvas.getContext('webgl2') || canvas.getContext('webgl'))
    );
  } catch {
    return false;
  }
}

export function App() {
  const runwayRef = useRef<HTMLDivElement>(null);
  const [locale, setLocale] = useState<Locale>('en');
  const [scrollProgress, setScrollProgress] = useState(0);
  const [clockSec, setClockSec] = useState(0);
  const [overrides, setOverrides] = useState<InteractiveOverrides>(INITIAL_OVERRIDES);
  const [manualMount, setManualMount] = useState<AdventureMountId | null>(null);
  const [isMobile, setIsMobile] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth <= 860 : false
  );
  const [reducedMotion, setReducedMotion] = useState(() =>
    typeof window !== 'undefined'
      ? window.matchMedia('(prefers-reduced-motion: reduce)').matches
      : false
  );
  const hasWebGL = useMemo(() => (typeof window !== 'undefined' ? detectWebGL() : true), []);

  // Track viewport width changes only (ignoring mobile URL-bar height-only resizes per Scroll World rule)
  useEffect(() => {
    let lastW = window.innerWidth;
    const onResize = () => {
      if (window.innerWidth !== lastW) {
        lastW = window.innerWidth;
        setIsMobile(lastW <= 860);
      }
    };
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    const onMotion = (e: MediaQueryListEvent) => setReducedMotion(e.matches);

    window.addEventListener('resize', onResize);
    mq.addEventListener('change', onMotion);
    return () => {
      window.removeEventListener('resize', onResize);
      mq.removeEventListener('change', onMotion);
    };
  }, []);

  // Single unified GSAP ScrollTrigger master progress (0..1) — native scroll, zero hijacking
  useEffect(() => {
    const el = runwayRef.current;
    if (!el) return;

    const trigger = ScrollTrigger.create({
      trigger: el,
      start: 'top top',
      end: 'bottom bottom',
      scrub: true,
      onUpdate: (self) => {
        setScrollProgress(self.progress);
      },
    });

    return () => {
      trigger.kill();
    };
  }, []);

  // Gentle 2Hz clock for recording timers and signal pulse animations
  useEffect(() => {
    const id = window.setInterval(() => {
      setClockSec((s) => s + 0.5);
      setOverrides((prev) => {
        if (!prev.bezelDemoActive) return prev;
        let nextFlash = prev.photoFlash > 0 ? Math.max(0, prev.photoFlash - 0.35) : 0;
        let nextRec = prev.isRecording ? prev.recordingSeconds + 0.5 : prev.recordingSeconds;
        if (nextFlash === prev.photoFlash && nextRec === prev.recordingSeconds) return prev;
        return { ...prev, photoFlash: nextFlash, recordingSeconds: nextRec };
      });
    }, 500);
    return () => window.clearInterval(id);
  }, []);

  const deviceState = useMemo(
    () => computeDeviceState(scrollProgress, locale, overrides, clockSec),
    [scrollProgress, locale, overrides, clockSec]
  );

  const activeBeat = SCENE_BEATS[deviceState.sceneIndex] ?? SCENE_BEATS[0];
  const isEs = locale === 'es';

  // Interactive Watch Bezel handlers (Scene 06)
  const handleStepMode = useCallback((delta: number) => {
    setOverrides((prev) => {
      if (prev.bezelDemoActive && prev.isRecording) return prev;
      const baseIdx = prev.bezelDemoActive ? prev.modeIndex : deviceState.modeIndex;
      const nextIdx = (baseIdx + delta + CAPTURE_MODES.length) % CAPTURE_MODES.length;
      const stepRad = (Math.PI * 2) / CAPTURE_MODES.length;
      const nextAngle = (prev.bezelDemoActive ? prev.bezelAngleRad : deviceState.bezelAngleRad) + delta * stepRad;
      return {
        ...prev,
        bezelDemoActive: true,
        modeIndex: nextIdx,
        bezelAngleRad: nextAngle,
      };
    });
  }, [deviceState.modeIndex, deviceState.bezelAngleRad]);

  const handleTriggerShutter = useCallback(() => {
    setOverrides((prev) => {
      const idx = prev.bezelDemoActive ? prev.modeIndex : deviceState.modeIndex;
      const mode = CAPTURE_MODES[idx] ?? CAPTURE_MODES[0];
      if (mode.kind === 'photo') {
        return {
          ...prev,
          bezelDemoActive: true,
          modeIndex: idx,
          isRecording: false,
          photoFlash: 1,
        };
      }
      const nextRec = !(prev.bezelDemoActive ? prev.isRecording : deviceState.isRecording);
      return {
        ...prev,
        bezelDemoActive: true,
        modeIndex: idx,
        isRecording: nextRec,
        recordingSeconds: nextRec ? 1 : 0,
      };
    });
  }, [deviceState.modeIndex, deviceState.isRecording]);

  const handleResetBezelAuto = useCallback(() => {
    setOverrides((prev) => ({
      ...prev,
      bezelDemoActive: false,
      isRecording: false,
      recordingSeconds: 0,
      photoFlash: 0,
    }));
  }, []);

  // Scene 07 Topology interactive selector
  const handleSelectTopology = useCallback((topology: ConnectionTopology) => {
    setOverrides((prev) => ({ ...prev, topology }));
  }, []);

  // Jump smoothly to any narrative chapter
  const scrollToProgress = useCallback((targetP: number) => {
    const el = runwayRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const docTop = window.scrollY + rect.top;
    const maxScroll = el.offsetHeight - window.innerHeight;
    window.scrollTo({
      top: docTop + maxScroll * targetP,
      behavior: reducedMotion ? 'auto' : 'smooth',
    });
  }, [reducedMotion]);

  // Outdoor Scene 04 opacity envelope (38% - 52%)
  const outdoorOpacity = useMemo(() => {
    if (scrollProgress < 0.37 || scrollProgress > 0.54) return 0;
    if (scrollProgress < 0.41) return (scrollProgress - 0.37) / 0.04;
    if (scrollProgress > 0.50) return Math.max(0, 1 - (scrollProgress - 0.50) / 0.04);
    return 1;
  }, [scrollProgress]);

  // Adventure Scene 08 opacity & local progress (89% - 95%)
  const adventureOpacity = useMemo(() => {
    if (scrollProgress < 0.88 || scrollProgress > 0.96) return 0;
    if (scrollProgress < 0.895) return (scrollProgress - 0.88) / 0.015;
    if (scrollProgress > 0.945) return Math.max(0, 1 - (scrollProgress - 0.945) / 0.015);
    return 1;
  }, [scrollProgress]);
  const adventureProgress = Math.max(0, Math.min(1, (scrollProgress - 0.89) / 0.06));
  const scrollMountIdx = Math.min(
    ADVENTURE_CONTEXTS.length - 1,
    Math.floor(adventureProgress * ADVENTURE_CONTEXTS.length)
  );
  const activeAdventureMount: AdventureMountId =
    manualMount ?? (ADVENTURE_CONTEXTS[scrollMountIdx]?.id as AdventureMountId) ?? 'helmet';

  // Lens iris transition flash right at 38.5% - 40.5%
  const lensIrisOpacity = useMemo(() => {
    const dist = Math.abs(scrollProgress - 0.39);
    if (dist > 0.018) return 0;
    return (1 - dist / 0.018) * 0.72;
  }, [scrollProgress]);

  return (
    <div className="app-shell">
      {/* Ultra-minimal top studio header */}
      <header className="topbar">
        <a
          href="#top"
          className="brand-link"
          onClick={(e) => {
            e.preventDefault();
            scrollToProgress(0);
          }}
        >
          <span className={`brand-rec-dot ${deviceState.isRecording ? 'is-live' : ''}`} />
          <span className="brand-name">InstaRemote</span>
        </a>

        <nav className="chapter-nav" aria-label="Story chapters">
          {SCENE_BEATS.map((beat) => (
            <button
              key={beat.id}
              type="button"
              className={`chapter-dot ${beat.index === deviceState.sceneIndex ? 'is-active' : ''}`}
              onClick={() => {
                if (beat.index === SCENE_BEATS.length - 1) {
                  document.getElementById('download')?.scrollIntoView({
                    behavior: reducedMotion ? 'auto' : 'smooth',
                  });
                } else {
                  scrollToProgress(beat.start + 0.02);
                }
              }}
              title={isEs ? beat.navLabel.es : beat.navLabel.en}
            >
              <span>{isEs ? beat.navLabel.es : beat.navLabel.en}</span>
            </button>
          ))}
        </nav>

        <div className="topbar-actions">
          <button
            type="button"
            className="lang-toggle"
            onClick={() => setLocale((l) => (l === 'en' ? 'es' : 'en'))}
            aria-label="Toggle language"
          >
            {locale === 'en' ? 'ES' : 'EN'}
          </button>
          <a
            href={LINKS.repo}
            target="_blank"
            rel="noreferrer"
            className="topbar-cta"
          >
            GitHub
          </a>
        </div>
      </header>

      {/* Hairline scroll progress indicator */}
      <div className="progress-rail" aria-hidden="true">
        <div
          className="progress-fill"
          style={{ transform: `scaleX(${scrollProgress})` }}
        />
      </div>

      {/* MASTER CINEMATIC SCROLL RUNWAY (0% -> 100%) */}
      <main id="top" ref={runwayRef} className="scroll-runway">
        <div className="sticky-viewport">
          {/* Scene 04 Outdoor Alpine Backdrop & Sports Telemetry */}
          <GPSTelemetry
            deviceState={deviceState}
            visible={outdoorOpacity > 0.02}
            opacity={outdoorOpacity}
          />

          {/* Scene 08 Connected Adventure Sequence */}
          <AdventureSequence
            visible={adventureOpacity > 0.02}
            opacity={adventureOpacity}
            activeMount={activeAdventureMount}
            onSelectMount={setManualMount}
            locale={locale}
          />

          {/* 3D Interactive Hardware Stage (or graceful non-WebGL fallback) */}
          {hasWebGL ? (
            <ProductScene
              deviceState={deviceState}
              isMobile={isMobile}
              reducedMotion={reducedMotion}
              activeAdventureMount={activeAdventureMount}
            />
          ) : (
            <div className="webgl-fallback">
              <img src="./screenshots/wear-video.png" alt="InstaRemote Wear OS Video" />
              <img src="./screenshots/wear-main.png" alt="InstaRemote Wear OS Photo HDR" />
            </div>
          )}

          {/* Subtle Optical Lens Push-Through Transition Vignette (Scene 03 -> 04) */}
          {lensIrisOpacity > 0.01 && (
            <div
              className="lens-transition-iris"
              style={{ opacity: lensIrisOpacity }}
              aria-hidden="true"
            />
          )}

          {/* EDITORIAL STORYBOARD OVERLAY */}
          <div className={`story-overlay story-overlay--${activeBeat.alignment}`}>
            <div className="story-copy">
              <span className="story-eyebrow">
                {isEs ? activeBeat.eyebrow.es : activeBeat.eyebrow.en}
              </span>

              {activeBeat.index === 0 ? (
                <h1 className="story-headline">
                  {(isEs ? activeBeat.headline.es : activeBeat.headline.en).map((line, i) => (
                    <span key={i} className="headline-line">
                      {line}
                    </span>
                  ))}
                </h1>
              ) : (
                <h2 className="story-headline">
                  {(isEs ? activeBeat.headline.es : activeBeat.headline.en).map((line, i) => (
                    <span key={i} className="headline-line">
                      {line}
                    </span>
                  ))}
                </h2>
              )}

              <p className="story-body">
                {isEs ? activeBeat.body.es : activeBeat.body.en}
              </p>

              {/* Scene 01 Hero CTAs */}
              {activeBeat.index === 0 && (
                <div className="cta-row">
                  <a
                    href={LINKS.releases}
                    target="_blank"
                    rel="noreferrer"
                    className="btn-primary"
                  >
                    {isEs ? 'Obtener InstaRemote' : 'Get InstaRemote'}
                  </a>
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => scrollToProgress(0.15)}
                  >
                    {isEs ? 'Explorar la experiencia' : 'Explore the experience'}
                  </button>
                </div>
              )}

              {/* Scene 02 Live BLE Connection State Pill */}
              {activeBeat.index === 1 && (
                <div className="live-status-strip">
                  <span
                    className={`status-dot status-dot--${deviceState.connectionStage}`}
                  />
                  <span>
                    {deviceState.connectionStage === 'scanning' &&
                      (isEs ? 'Buscando Insta360 X3...' : 'Scanning for Insta360 X3...')}
                    {deviceState.connectionStage === 'found' &&
                      (isEs ? 'Detectada: X3 9D4EAA (-52 dBm)' : 'Detected: X3 9D4EAA (-52 dBm)')}
                    {deviceState.connectionStage === 'connecting' &&
                      (isEs ? 'Enlazando BLE BE80...' : 'Handshaking BLE BE80...')}
                    {deviceState.connectionStage === 'connected' &&
                      (isEs ? 'Conectada · X3 9D4EAA lista' : 'Connected · X3 9D4EAA ready')}
                  </span>
                </div>
              )}

              {/* Scene 03 Synchronized Capture State Readout */}
              {activeBeat.index === 2 && (
                <div className="live-status-strip">
                  <span
                    className={`status-dot ${deviceState.isRecording ? 'status-dot--rec' : 'status-dot--connected'}`}
                  />
                  <span>
                    {deviceState.isRecording
                      ? `REC · ${CAPTURE_MODES[deviceState.modeIndex].resolution}`
                      : deviceState.modeIndex === 4
                        ? isEs
                          ? 'Modo Foto · Disparo sincronizado'
                          : 'Photo Mode · Synchronized Shutter'
                        : isEs
                          ? 'Lista · Teléfono y X3 sincronizados'
                          : 'Ready · Phone & X3 synchronized'}
                  </span>
                </div>
              )}

              {/* Scene 05 Discreet Wear OS Badge */}
              {activeBeat.index === 4 && (
                <div className="wear-compat-pill">
                  <span>{isEs ? 'Cualquier reloj Wear OS 3+' : 'Any Wear OS 3+ Watch'}</span>
                  <span>·</span>
                  <span>{isEs ? 'Táctil, corona o bisel' : 'Touch, crown or bezel'}</span>
                </div>
              )}

              {/* Scene 06 Interactive Rotating Bezel Controls */}
              <WatchBezelInteraction
                visible={activeBeat.index === 5}
                locale={locale}
                modeIndex={deviceState.modeIndex}
                isRecording={deviceState.isRecording}
                recordingSeconds={deviceState.recordingSeconds}
                onStepMode={handleStepMode}
                onTriggerShutter={handleTriggerShutter}
                onResetAuto={handleResetBezelAuto}
                isInteractive={deviceState.interactiveActive}
              />

              {/* Scene 07 Interactive Connection Topology Selector */}
              {activeBeat.index === 6 && (
                <div className="topology-panel">
                  <div className="topology-tabs" role="tablist" aria-label="Connection modes">
                    {(['phone-direct', 'watch-direct', 'companion'] as ConnectionTopology[]).map(
                      (modeKey) => {
                        const active = deviceState.topology === modeKey;
                        return (
                          <button
                            key={modeKey}
                            type="button"
                            role="tab"
                            aria-selected={active}
                            className={`topology-tab ${active ? 'is-active' : ''}`}
                            onClick={() => handleSelectTopology(modeKey)}
                          >
                            {isEs
                              ? TOPOLOGY_INFO[modeKey].label.es
                              : TOPOLOGY_INFO[modeKey].label.en}
                          </button>
                        );
                      }
                    )}
                  </div>
                  <div className="topology-card">
                    <span className="topology-badge">
                      {isEs
                        ? TOPOLOGY_INFO[deviceState.topology].badge.es
                        : TOPOLOGY_INFO[deviceState.topology].badge.en}
                    </span>
                    <p>
                      {isEs
                        ? TOPOLOGY_INFO[deviceState.topology].summary.es
                        : TOPOLOGY_INFO[deviceState.topology].summary.en}
                    </p>
                  </div>
                </div>
              )}

              {/* Scene 09 Finale CTAs + Real Links */}
              {activeBeat.index === 8 && (
                <div className="finale-actions">
                  <div className="cta-row cta-row--center">
                    <a
                      href={LINKS.releases}
                      target="_blank"
                      rel="noreferrer"
                      className="btn-primary"
                    >
                      {isEs ? 'Descargar para Android' : 'Download for Android'}
                    </a>
                    <a
                      href={LINKS.repo}
                      target="_blank"
                      rel="noreferrer"
                      className="btn-secondary"
                    >
                      {isEs ? 'Ver en GitHub' : 'View on GitHub'}
                    </a>
                  </div>
                  <div className="finale-sublinks">
                    <a href={LINKS.wearGuide} target="_blank" rel="noreferrer">
                      Wear OS
                    </a>
                    <a href="#compatibility">{isEs ? 'Compatibilidad' : 'Compatibility'}</a>
                    <a href={LINKS.documentation} target="_blank" rel="noreferrer">
                      {isEs ? 'Documentación' : 'Documentation'}
                    </a>
                    <a href="#privacy">{isEs ? 'Privacidad' : 'Privacy'}</a>
                    <a href={LINKS.kofi} target="_blank" rel="noreferrer">
                      {isEs ? 'Apoyar en Ko-fi ♥' : 'Support on Ko-fi ♥'}
                    </a>
                  </div>
                </div>
              )}
            </div>
          </div>

          {/* Extremely subtle scroll cue on Scene 01 */}
          {scrollProgress < 0.04 && (
            <div className="scroll-cue" aria-hidden="true">
              <span>{isEs ? 'Desplaza para explorar' : 'Scroll to explore'}</span>
              <span className="scroll-cue-line" />
            </div>
          )}
        </div>
      </main>

      {/* Post-Experience Semantic HTML: Real Screenshots, Compatibility, FAQ & Privacy */}
      <PostExperienceSections locale={locale} />
    </div>
  );
}

export default App;
