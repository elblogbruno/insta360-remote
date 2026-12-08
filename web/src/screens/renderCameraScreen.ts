import { CAPTURE_MODES } from '../config/content';
import { formatHms, SharedDeviceState } from '../state/RecordingState';

/**
 * Dynamic CanvasTexture renderer for the Insta360 X3 2.29" curved front touchscreen.
 * Synchronized 1:1 with the shared RecordingState machine.
 */
export function renderCameraScreen(
  ctx: CanvasRenderingContext2D,
  width: number,
  height: number,
  state: SharedDeviceState
): void {
  const mode = CAPTURE_MODES[state.modeIndex] ?? CAPTURE_MODES[0];
  const connected = state.connectionStage === 'connected';

  // Live optical viewfinder gradient backdrop
  const grad = ctx.createLinearGradient(0, 0, 0, height);
  if (state.sceneIndex === 3 || state.sceneIndex === 7) {
    // Alpine outdoor horizon in adventure scenes
    grad.addColorStop(0, '#0F2537');
    grad.addColorStop(0.45, '#1E3A52');
    grad.addColorStop(0.55, '#19232B');
    grad.addColorStop(1, '#090C10');
  } else {
    // Dark studio reflection viewfinder
    grad.addColorStop(0, '#10141B');
    grad.addColorStop(0.5, '#0B0D12');
    grad.addColorStop(1, '#050608');
  }
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, width, height);

  // Subtle 360 spherical horizon grid lines
  ctx.strokeStyle = 'rgba(255,255,255,0.06)';
  ctx.lineWidth = 1.5;
  ctx.beginPath();
  ctx.ellipse(width / 2, height * 0.5, width * 0.44, height * 0.14, 0, 0, Math.PI * 2);
  ctx.stroke();
  ctx.beginPath();
  ctx.moveTo(0, height * 0.5);
  ctx.lineTo(width, height * 0.5);
  ctx.stroke();

  // Top bar: SD + Battery + BLE/GPS badges
  ctx.fillStyle = 'rgba(0,0,0,0.45)';
  ctx.fillRect(0, 0, width, 68);

  ctx.textAlign = 'left';
  ctx.fillStyle = '#E5E7EB';
  ctx.font = '600 22px "JetBrains Mono", monospace';
  ctx.fillText(`SD ${state.storageGb}G`, 24, 44);

  // BLE connected indicator
  if (connected) {
    ctx.fillStyle = '#38BDF8';
    ctx.font = '700 20px "JetBrains Mono", monospace';
    ctx.textAlign = 'center';
    ctx.fillText(state.telemetry.gpsActive ? 'BT · GPS' : 'BT', width / 2 + 12, 44);
  }

  // Battery
  ctx.textAlign = 'right';
  ctx.fillStyle = '#34C759';
  ctx.font = '700 22px "JetBrains Mono", monospace';
  ctx.fillText(`${state.batteryPct}%`, width - 24, 44);

  // Center Recording Timer OR Ready Indicator
  if (state.isRecording) {
    // Red recording pill
    const pillW = 240;
    const pillH = 56;
    const px = (width - pillW) / 2;
    const py = 96;
    ctx.fillStyle = 'rgba(255, 59, 48, 0.92)';
    ctx.beginPath();
    ctx.roundRect(px, py, pillW, pillH, 28);
    ctx.fill();

    ctx.beginPath();
    ctx.arc(px + 30, py + 28, 8, 0, Math.PI * 2);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();

    ctx.fillStyle = '#FFFFFF';
    ctx.font = '700 28px "JetBrains Mono", monospace';
    ctx.textAlign = 'center';
    ctx.fillText(formatHms(state.recordingSeconds), width / 2 + 14, py + 38);
  } else {
    // Center 360 crosshair
    ctx.strokeStyle = 'rgba(255,255,255,0.22)';
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.arc(width / 2, height * 0.48, 42, 0, Math.PI * 2);
    ctx.stroke();
    ctx.fillStyle = 'rgba(255,255,255,0.65)';
    ctx.font = '600 20px "Space Grotesk", Inter, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('360°', width / 2, height * 0.48 + 7);
  }

  // Bottom HUD: Active Mode & Resolution
  ctx.fillStyle = 'rgba(0,0,0,0.62)';
  ctx.fillRect(0, height - 144, width, 144);

  // Mode Accent Bar
  ctx.fillStyle = mode.accent;
  ctx.fillRect(width / 2 - 44, height - 134, 88, 5);

  ctx.textAlign = 'center';
  ctx.fillStyle = '#FFFFFF';
  ctx.font = '700 32px "Space Grotesk", Inter, sans-serif';
  ctx.fillText(mode.label.en.toUpperCase(), width / 2, height - 80);

  ctx.fillStyle = '#B5BAC4';
  ctx.font = '600 24px "JetBrains Mono", monospace';
  ctx.fillText(mode.resolution, width / 2, height - 36);

  // Recording border glow
  if (state.isRecording) {
    ctx.strokeStyle = '#FF3B30';
    ctx.lineWidth = 10;
    ctx.strokeRect(5, 5, width - 10, height - 10);
  }

  // Photo shutter flash
  if (state.photoFlash > 0.02) {
    ctx.fillStyle = `rgba(255,255,255,${state.photoFlash * 0.85})`;
    ctx.fillRect(0, 0, width, height);
  }
}
