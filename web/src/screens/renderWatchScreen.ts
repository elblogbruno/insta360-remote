import { CAPTURE_MODES } from '../config/content';
import { formatHms, SharedDeviceState } from '../state/RecordingState';

/**
 * Pixel-accurate circular AMOLED Wear OS renderer reconstructing WearUi.kt
 * and docs/screenshots/wear-video.png & wear-main.png.
 */
export function renderWatchScreen(
  ctx: CanvasRenderingContext2D,
  size: number,
  state: SharedDeviceState
): void {
  const cx = size / 2;
  const cy = size / 2;
  const r = size / 2;
  const isEs = state.locale === 'es';
  const mode = CAPTURE_MODES[state.modeIndex] ?? CAPTURE_MODES[0];
  const connected = state.connectionStage === 'connected';
  const isPhoto = mode.kind === 'photo' && !state.isRecording;

  // Pure OLED black circular clip
  ctx.clearRect(0, 0, size, size);
  ctx.save();
  ctx.beginPath();
  ctx.arc(cx, cy, r - 2, 0, Math.PI * 2);
  ctx.clip();

  ctx.fillStyle = '#000000';
  ctx.fillRect(0, 0, size, size);

  // 1. Perimeter 7-segment BezelModeRing (matching wear-video.png & wear-main.png!)
  // Arcs span from -42 deg clockwise around the bottom to +222 deg (leaving top clock open)
  const count = CAPTURE_MODES.length;
  const totalSweep = (264 * Math.PI) / 180;
  const startBase = (-42 * Math.PI) / 180;
  const gap = 0.085;
  const segSweep = (totalSweep - gap * (count - 1)) / count;
  const ringR = r - 18;

  for (let i = 0; i < count; i++) {
    const a0 = startBase + i * (segSweep + gap);
    const a1 = a0 + segSweep;
    const isActive = i === state.modeIndex;
    ctx.beginPath();
    ctx.arc(cx, cy, ringR, a0, a1);
    ctx.lineCap = 'round';
    ctx.lineWidth = isActive || state.isRecording ? 11 : 7;
    if (state.isRecording) {
      ctx.strokeStyle = '#FF3B30';
    } else if (isActive && connected) {
      ctx.strokeStyle = mode.accent;
    } else {
      ctx.strokeStyle = '#2A2A2D';
    }
    ctx.stroke();
  }

  // 2. Top Digital TimeText
  ctx.textAlign = 'center';
  ctx.fillStyle = '#D1D1D6';
  ctx.font = '700 38px Inter, system-ui, sans-serif';
  ctx.fillText('12:33', cx, 58);

  // 3. TopStatusRow: green dot + battery + GPS indicator
  const statusY = 92;
  // Connection dot
  ctx.beginPath();
  ctx.arc(cx - 72, statusY - 6, 8, 0, Math.PI * 2);
  ctx.fillStyle = connected ? '#34C759' : '#71717A';
  ctx.fill();

  // Battery text
  ctx.fillStyle = '#E5E5EA';
  ctx.font = '600 24px Inter, system-ui, sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText(`${state.batteryPct}%`, cx - 6, statusY + 2);

  // GPS crosshair icon
  const gpsX = cx + 62;
  const gpsY = statusY - 6;
  ctx.strokeStyle = state.telemetry.gpsActive ? '#34C759' : '#FF6B6B';
  ctx.lineWidth = 3;
  ctx.beginPath();
  ctx.arc(gpsX, gpsY, 10, 0, Math.PI * 2);
  ctx.stroke();
  ctx.beginPath();
  ctx.arc(gpsX, gpsY, 3.5, 0, Math.PI * 2);
  ctx.fillStyle = state.telemetry.gpsActive ? '#34C759' : '#FF6B6B';
  ctx.fill();
  if (!state.telemetry.gpsActive) {
    ctx.beginPath();
    ctx.moveTo(gpsX - 13, gpsY - 13);
    ctx.lineTo(gpsX + 13, gpsY + 13);
    ctx.stroke();
  }

  // 4. Mode Selector Pill OR Recording Timer
  if (state.isRecording) {
    ctx.textAlign = 'center';
    ctx.fillStyle = '#FF3B30';
    ctx.font = '700 34px "JetBrains Mono", monospace';
    ctx.fillText(formatHms(state.recordingSeconds), cx, 152);
    ctx.fillStyle = '#B0B0B5';
    ctx.font = '500 18px Inter, system-ui, sans-serif';
    ctx.fillText(isEs ? mode.label.es : mode.label.en, cx, 178);
  } else {
    const pillW = 264;
    const pillH = 56;
    const px = cx - pillW / 2;
    const py = 122;
    roundRect(ctx, px, py, pillW, pillH, 28);
    ctx.fillStyle = '#18181B';
    ctx.fill();
    ctx.strokeStyle = `${mode.accent}AA`;
    ctx.lineWidth = 2.5;
    ctx.stroke();

    // Chevrons
    ctx.fillStyle = '#8E8E93';
    ctx.font = '600 24px Inter, system-ui, sans-serif';
    ctx.textAlign = 'left';
    ctx.fillText('‹', px + 18, py + 36);
    ctx.textAlign = 'right';
    ctx.fillText('›', px + pillW - 18, py + 36);

    // Accent dot + Mode Label
    ctx.beginPath();
    ctx.arc(cx - 64, py + 28, 7, 0, Math.PI * 2);
    ctx.fillStyle = mode.accent;
    ctx.fill();

    ctx.fillStyle = '#FFFFFF';
    ctx.font = '700 26px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(isEs ? mode.label.es : mode.label.en, cx + 12, py + 37);
  }

  // 5. Center Adaptive Shutter Button
  const shY = 286;
  const outerR = 88;
  const innerR = state.recButtonPressed ? 70 : 75;

  ctx.beginPath();
  ctx.arc(cx, shY, outerR, 0, Math.PI * 2);
  ctx.strokeStyle = state.isRecording ? '#FF3B30' : isPhoto ? '#FFFFFF' : '#FF3B30';
  ctx.lineWidth = 7;
  ctx.stroke();

  ctx.beginPath();
  ctx.arc(cx, shY, innerR, 0, Math.PI * 2);
  ctx.fillStyle = state.isRecording ? '#1F0F10' : isPhoto ? '#FFFFFF' : '#FF3B30';
  ctx.fill();

  if (state.isRecording) {
    roundRect(ctx, cx - 26, shY - 26, 52, 52, 12);
    ctx.fillStyle = '#FF3B30';
    ctx.fill();
  } else if (isPhoto) {
    // Camera silhouette (matches wear-main.png)
    roundRect(ctx, cx - 30, shY - 20, 60, 44, 10);
    ctx.fillStyle = '#000000';
    ctx.fill();
    roundRect(ctx, cx - 14, shY - 28, 28, 12, 4);
    ctx.fill();
    ctx.beginPath();
    ctx.arc(cx, shY + 2, 12, 0, Math.PI * 2);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();
    ctx.beginPath();
    ctx.arc(cx, shY + 2, 7, 0, Math.PI * 2);
    ctx.fillStyle = '#000000';
    ctx.fill();
  } else {
    ctx.fillStyle = '#FFFFFF';
    ctx.font = '700 44px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('REC', cx, shY + 15);
  }

  // 6. Bottom circular Info & Settings buttons
  const botY = 426;
  [cx - 64, cx + 64].forEach((bx, idx) => {
    ctx.beginPath();
    ctx.arc(bx, botY, 32, 0, Math.PI * 2);
    ctx.fillStyle = '#1C1C1E';
    ctx.fill();
    ctx.fillStyle = '#E5E5EA';
    ctx.font = '700 28px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(idx === 0 ? 'i' : '⚙', bx, botY + 10);
  });

  // Photo flash overlay
  if (state.photoFlash > 0.02) {
    ctx.fillStyle = `rgba(255,255,255,${state.photoFlash * 0.7})`;
    ctx.fillRect(0, 0, size, size);
  }

  ctx.restore();
}

function roundRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + r);
  ctx.lineTo(x + w, y + h - r);
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  ctx.lineTo(x + r, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - r);
  ctx.lineTo(x, y + r);
  ctx.quadraticCurveTo(x, y, x + r, y);
  ctx.closePath();
}
