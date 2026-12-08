import { useCallback, useRef } from 'react';
import { CAPTURE_MODES, Locale } from '../../config/content';
import { formatHms } from '../../state/RecordingState';

interface WatchBezelInteractionProps {
  visible: boolean;
  locale: Locale;
  modeIndex: number;
  isRecording: boolean;
  recordingSeconds: number;
  onStepMode: (delta: number) => void;
  onTriggerShutter: () => void;
  onResetAuto: () => void;
  isInteractive: boolean;
}

/**
 * Scene 06 — Interactive Rotating Bezel Demonstration.
 * Clearly identified as a simulated hardware demo (does not connect to a real camera).
 * Visitors can drag the circular bezel ring with mouse or finger, step modes with buttons,
 * or tap the center shutter to simulate REC / STOP / Photo capture in sync with the 3D Watch.
 */
export function WatchBezelInteraction({
  visible,
  locale,
  modeIndex,
  isRecording,
  recordingSeconds,
  onStepMode,
  onTriggerShutter,
  onResetAuto,
  isInteractive,
}: WatchBezelInteractionProps) {
  const isEs = locale === 'es';
  const dialRef = useRef<HTMLDivElement>(null);
  const lastAngleRef = useRef<number | null>(null);
  const accumRadRef = useRef<number>(0);

  const mode = CAPTURE_MODES[modeIndex] ?? CAPTURE_MODES[0];

  const getPointerAngle = useCallback((clientX: number, clientY: number): number | null => {
    const el = dialRef.current;
    if (!el) return null;
    const rect = el.getBoundingClientRect();
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    return Math.atan2(clientY - cy, clientX - cx);
  }, []);

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    lastAngleRef.current = getPointerAngle(e.clientX, e.clientY);
    accumRadRef.current = 0;
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (lastAngleRef.current === null) return;
    const angle = getPointerAngle(e.clientX, e.clientY);
    if (angle === null) return;

    let delta = angle - lastAngleRef.current;
    if (delta > Math.PI) delta -= Math.PI * 2;
    if (delta < -Math.PI) delta += Math.PI * 2;
    lastAngleRef.current = angle;
    accumRadRef.current += delta;

    const detentThreshold = 0.42; // ~24 deg per mechanical click
    if (Math.abs(accumRadRef.current) >= detentThreshold) {
      const dir = accumRadRef.current > 0 ? 1 : -1;
      accumRadRef.current = 0;
      onStepMode(dir);
    }
  };

  const handlePointerUp = () => {
    lastAngleRef.current = null;
    accumRadRef.current = 0;
  };

  if (!visible) return null;

  return (
    <div className="bezel-demo-panel" role="region" aria-label="Interactive Galaxy Watch Bezel Demo">
      <div className="bezel-demo-header">
        <span className="demo-badge">
          {isEs ? 'DEMO INTERACTIVA · SIMULACIÓN' : 'INTERACTIVE DEMO · SIMULATED'}
        </span>
        {isInteractive && (
          <button type="button" className="demo-reset-btn" onClick={onResetAuto}>
            {isEs ? 'Sincronizar con scroll' : 'Sync with scroll'}
          </button>
        )}
      </div>

      <div className="bezel-demo-controls">
        {/* Draggable Bezel Ring */}
        <div
          ref={dialRef}
          className="bezel-drag-ring"
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerUp}
          onPointerCancel={handlePointerUp}
          title={isEs ? 'Arrastra para girar el bisel' : 'Drag to rotate the bezel'}
          style={{ ['--mode-accent' as string]: mode.accent }}
        >
          <span className="bezel-drag-hint">
            {isEs ? 'Arrastra el bisel' : 'Drag bezel'}
          </span>
          <button
            type="button"
            className={`bezel-shutter-btn ${isRecording ? 'is-recording' : ''} ${mode.kind === 'photo' ? 'is-photo' : ''}`}
            onPointerDown={(e) => e.stopPropagation()}
            onClick={onTriggerShutter}
          >
            {isRecording ? (
              <span className="shutter-stop-sq" />
            ) : mode.kind === 'photo' ? (
              <span className="shutter-cam-label">{isEs ? 'FOTO' : 'SNAP'}</span>
            ) : (
              <span>REC</span>
            )}
          </button>
        </div>

        <div className="bezel-demo-meta">
          <div className="bezel-mode-row">
            <button
              type="button"
              className="step-btn"
              onClick={() => onStepMode(-1)}
              aria-label={isEs ? 'Modo anterior' : 'Previous mode'}
            >
              ‹
            </button>
            <div className="bezel-mode-readout">
              <span className="mode-dot" style={{ background: mode.accent }} />
              <strong>{isEs ? mode.label.es : mode.label.en}</strong>
              <span className="mode-res">{mode.resolution}</span>
            </div>
            <button
              type="button"
              className="step-btn"
              onClick={() => onStepMode(1)}
              aria-label={isEs ? 'Modo siguiente' : 'Next mode'}
            >
              ›
            </button>
          </div>

          <div className="bezel-status-line">
            {isRecording ? (
              <span className="rec-live-tag">● REC {formatHms(recordingSeconds)}</span>
            ) : (
              <span>
                {isEs
                  ? '7 modos reales de Wear OS · Sin conexión a cámara real'
                  : '7 real Wear OS modes · Simulated state only'}
              </span>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
