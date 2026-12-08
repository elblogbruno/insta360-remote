import { useEffect, useRef } from 'react';
import { SharedDeviceState } from '../../state/RecordingState';

interface GPSTelemetryProps {
  deviceState: SharedDeviceState;
  visible: boolean;
  opacity: number;
}

/**
 * Scene 04 — Outdoor Alpine Adventure Backdrop + Refined Sports GNSS Telemetry Overlay.
 * Draws a kinetic alpine mountain road/trail canvas synchronized deterministically to scroll
 * (and ready to swap in a frame-locked Scroll World video via ScrollWorldScrubber when approved).
 */
export function GPSTelemetry({ deviceState, visible, opacity }: GPSTelemetryProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const isEs = deviceState.locale === 'es';
  const t = deviceState.telemetry.routeProgress;

  // Render kinetic alpine mountain-pass perspective backdrop driven by scroll progress `t`
  useEffect(() => {
    if (!visible || opacity < 0.02) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = (canvas.width = 1280);
    const h = (canvas.height = 720);

    // Dusk alpine sky
    const sky = ctx.createLinearGradient(0, 0, 0, h * 0.58);
    sky.addColorStop(0, '#070C14');
    sky.addColorStop(0.55, '#13263A');
    sky.addColorStop(1, '#264357');
    ctx.fillStyle = sky;
    ctx.fillRect(0, 0, w, h);

    // Subtle golden alpine ridge glow
    const sunX = w * (0.28 + t * 0.14);
    const sunGrad = ctx.createRadialGradient(sunX, h * 0.46, 10, sunX, h * 0.46, 360);
    sunGrad.addColorStop(0, 'rgba(255, 214, 0, 0.24)');
    sunGrad.addColorStop(0.5, 'rgba(56, 189, 248, 0.08)');
    sunGrad.addColorStop(1, 'rgba(8, 9, 11, 0)');
    ctx.fillStyle = sunGrad;
    ctx.fillRect(0, 0, w, h);

    // Distant mountain silhouettes (parallax with scroll)
    const drawRidge = (baseY: number, amp: number, freq: number, shift: number, color: string) => {
      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let x = 0; x <= w; x += 24) {
        const nx = x / w;
        const y =
          baseY -
          Math.abs(Math.sin(nx * freq + shift)) * amp -
          Math.cos(nx * freq * 2.1 - shift * 0.6) * (amp * 0.35);
        ctx.lineTo(x, y);
      }
      ctx.lineTo(w, h);
      ctx.closePath();
      ctx.fillStyle = color;
      ctx.fill();
    };

    drawRidge(h * 0.55, 115, 4.2, t * 0.65, '#0F1B29');
    drawRidge(h * 0.61, 88, 6.0, t * 1.15 + 1.2, '#0B131D');

    // Ground / Mountain pass asphalt plane
    const ground = ctx.createLinearGradient(0, h * 0.56, 0, h);
    ground.addColorStop(0, '#10151D');
    ground.addColorStop(1, '#08090B');
    ctx.fillStyle = ground;
    ctx.fillRect(0, h * 0.56, w, h * 0.44);

    // Perspective mountain road ribbon curving forward with speed lines
    const vpX = w * (0.44 + Math.sin(t * Math.PI * 1.6) * 0.08);
    const vpY = h * 0.56;
    ctx.beginPath();
    ctx.moveTo(vpX - 24, vpY);
    ctx.lineTo(vpX + 24, vpY);
    ctx.lineTo(w * 0.82, h);
    ctx.lineTo(w * 0.06, h);
    ctx.closePath();
    ctx.fillStyle = '#14171D';
    ctx.fill();

    // Road center dashed markers moving toward viewer with scroll
    ctx.strokeStyle = 'rgba(255, 214, 0, 0.55)';
    ctx.lineWidth = 3;
    for (let i = 0; i < 10; i++) {
      const z0 = ((i / 10 + t * 2.4) % 1);
      const z1 = Math.min(1, z0 + 0.045);
      const y0 = vpY + Math.pow(z0, 2.2) * (h - vpY);
      const y1 = vpY + Math.pow(z1, 2.2) * (h - vpY);
      const x0 = vpX + (w * 0.44 - vpX) * Math.pow(z0, 1.5);
      const x1 = vpX + (w * 0.44 - vpX) * Math.pow(z1, 1.5);
      ctx.beginPath();
      ctx.moveTo(x0, y0);
      ctx.lineTo(x1, y1);
      ctx.stroke();
    }

    // Subtle dark vignette for legible editorial typography
    const vig = ctx.createRadialGradient(w * 0.5, h * 0.5, h * 0.25, w * 0.5, h * 0.5, w * 0.72);
    vig.addColorStop(0, 'rgba(8,9,11,0)');
    vig.addColorStop(1, 'rgba(8,9,11,0.78)');
    ctx.fillStyle = vig;
    ctx.fillRect(0, 0, w, h);
  }, [visible, opacity, t]);

  if (!visible && opacity <= 0.01) return null;

  const pathLen = 360;
  const dashOffset = pathLen * (1 - Math.max(0.05, t));

  return (
    <>
      <div
        className="outdoor-layer"
        style={{ opacity, pointerEvents: 'none' }}
        aria-hidden={!visible}
      >
        <canvas ref={canvasRef} className="outdoor-canvas" />
      </div>

      {/* Refined Sports Telemetry Overlay ABOVE the 3D Canvas */}
      <div
        className="telemetry-hud"
        style={{ opacity, pointerEvents: 'none' }}
        aria-hidden={!visible}
      >
        <div className="telemetry-top-row">
          <div className="gps-badge">
            <span className="gps-dot" />
            <span>
              GNSS LOCK · {deviceState.telemetry.satellites} SAT · ±{deviceState.telemetry.accuracyM}m
            </span>
          </div>
          <div className="gps-stream-note">
            {isEs
              ? 'Coordenadas transmitidas en vivo a la X3 · Exportable GPX / CSV'
              : 'Live GPS streamed to X3 · GPX & CSV track export'}
          </div>
        </div>

        <div className="telemetry-grid">
          <div className="telemetry-stat">
            <span className="stat-label">{isEs ? 'VELOCIDAD' : 'SPEED'}</span>
            <span className="stat-value">
              {deviceState.telemetry.speedKmh.toFixed(1)}
              <small> km/h</small>
            </span>
          </div>
          <div className="telemetry-stat">
            <span className="stat-label">{isEs ? 'ALTITUD' : 'ELEVATION'}</span>
            <span className="stat-value">
              {deviceState.telemetry.altitudeM}
              <small> m</small>
            </span>
          </div>
          <div className="telemetry-stat">
            <span className="stat-label">{isEs ? 'DISTANCIA' : 'DISTANCE'}</span>
            <span className="stat-value">
              {deviceState.telemetry.distanceKm.toFixed(2)}
              <small> km</small>
            </span>
          </div>

          {/* Live SVG GPS Route Trace drawn deterministically by scroll */}
          <div className="telemetry-route">
            <span className="stat-label">{isEs ? 'TRAYECTORIA GPS' : 'GPS ROUTE'}</span>
            <svg viewBox="0 0 240 68" className="route-svg" aria-hidden="true">
              <path
                d="M 12 56 C 42 52, 54 22, 86 28 C 118 34, 132 10, 168 18 C 198 25, 212 12, 228 10"
                fill="none"
                stroke="rgba(255,255,255,0.16)"
                strokeWidth="2.5"
                strokeLinecap="round"
              />
              <path
                d="M 12 56 C 42 52, 54 22, 86 28 C 118 34, 132 10, 168 18 C 198 25, 212 12, 228 10"
                fill="none"
                stroke="#FFD600"
                strokeWidth="3"
                strokeLinecap="round"
                strokeDasharray={pathLen}
                strokeDashoffset={dashOffset}
              />
            </svg>
          </div>
        </div>
      </div>
    </>
  );
}
