import { CAPTURE_MODES } from '../config/content';
import { formatHms, SharedDeviceState } from '../state/RecordingState';

/**
 * Pixel-accurate HTML5 Canvas renderer of the real InstaRemote Android Compose app
 * (reconstructed directly from app-mobile MobileTheme.kt, CameraScreen.kt, OtherScreens.kt,
 * and docs/screenshots/mobile-camera.png).
 */
export function renderPhoneScreen(
  ctx: CanvasRenderingContext2D,
  width: number,
  height: number,
  state: SharedDeviceState
): void {
  const isEs = state.locale === 'es';
  const mode = CAPTURE_MODES[state.modeIndex] ?? CAPTURE_MODES[0];

  // Exact DarkPalette from MobileTheme.kt
  const BG = '#09090B';
  const SURFACE = '#121216';
  const SURFACE_VAR = '#1C1C22';
  const BORDER = '#27272F';
  const ON_SURFACE = '#F4F4F5';
  const MUTED = '#A1A1AA';
  const REC_RED = '#FF3B30';
  const SIGNAL_GREEN = '#34C759';
  const PHOTO_CYAN = '#38BDF8';
  const BRAND_BLUE = '#3B82F6';
  const SIM_AMBER = '#FFB300';

  ctx.clearRect(0, 0, width, height);
  ctx.fillStyle = BG;
  ctx.fillRect(0, 0, width, height);

  // Status bar
  ctx.fillStyle = ON_SURFACE;
  ctx.font = '600 22px Inter, system-ui, sans-serif';
  ctx.textAlign = 'left';
  ctx.fillText('12:33', 34, 46);

  // Right status indicators (BLE + Signal + Battery)
  ctx.textAlign = 'right';
  ctx.fillStyle = state.connectionStage === 'connected' ? SIGNAL_GREEN : MUTED;
  ctx.font = '600 18px "JetBrains Mono", monospace';
  ctx.fillText('BLE', width - 115, 45);
  roundRect(ctx, width - 92, 27, 56, 24, 6);
  ctx.fillStyle = '#243B2A';
  ctx.fill();
  ctx.fillStyle = SIGNAL_GREEN;
  ctx.font = '700 16px Inter, system-ui, sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText('84%', width - 64, 45);

  // Camera punch-hole
  ctx.beginPath();
  ctx.arc(width / 2, 36, 11, 0, Math.PI * 2);
  ctx.fillStyle = '#000000';
  ctx.fill();

  const pad = 26;
  const cardW = width - pad * 2;

  if (state.phoneView === 'scan') {
    drawScanView(ctx, width, height, pad, cardW, state, isEs, {
      SURFACE,
      SURFACE_VAR,
      BORDER,
      ON_SURFACE,
      MUTED,
      SIGNAL_GREEN,
      BRAND_BLUE,
      SIM_AMBER,
    });
  } else if (state.phoneView === 'activity') {
    drawActivityView(ctx, width, height, pad, cardW, state, isEs, {
      SURFACE,
      SURFACE_VAR,
      BORDER,
      ON_SURFACE,
      MUTED,
      REC_RED,
      SIGNAL_GREEN,
      PHOTO_CYAN,
      BRAND_BLUE,
      SIM_AMBER,
    });
  } else {
    drawCameraView(ctx, width, height, pad, cardW, state, mode, isEs, {
      SURFACE,
      SURFACE_VAR,
      BORDER,
      ON_SURFACE,
      MUTED,
      REC_RED,
      SIGNAL_GREEN,
      PHOTO_CYAN,
      BRAND_BLUE,
      SIM_AMBER,
    });
  }

  // Bottom Navigation Bar (5 real tabs from MainActivity.kt / mobile-camera.png)
  const navY = height - 118;
  ctx.fillStyle = '#111115';
  ctx.fillRect(0, navY, width, 118);
  ctx.strokeStyle = BORDER;
  ctx.lineWidth = 1.5;
  ctx.beginPath();
  ctx.moveTo(0, navY);
  ctx.lineTo(width, navY);
  ctx.stroke();

  const tabs = isEs
    ? ['Cámara', 'Actividad', 'Historial', 'Dispos.', 'Diag.']
    : ['Camera', 'Activity', 'History', 'Devices', 'Diag.'];
  const activeTab = state.phoneView === 'scan' ? 3 : state.phoneView === 'activity' ? 1 : 0;

  tabs.forEach((label, i) => {
    const cx = (width / 5) * (i + 0.5);
    const isActive = i === activeTab;
    if (isActive) {
      roundRect(ctx, cx - 36, navY + 14, 72, 34, 17);
      ctx.fillStyle = 'rgba(59,130,246,0.22)';
      ctx.fill();
    }
    ctx.beginPath();
    ctx.arc(cx, navY + 31, 8, 0, Math.PI * 2);
    ctx.fillStyle = isActive ? '#E0F2FE' : MUTED;
    ctx.fill();

    ctx.fillStyle = isActive ? ON_SURFACE : MUTED;
    ctx.font = `${isActive ? '600' : '500'} 15px Inter, system-ui, sans-serif`;
    ctx.textAlign = 'center';
    ctx.fillText(label, cx, navY + 72);
  });

  // Android gesture pill
  roundRect(ctx, width / 2 - 70, height - 20, 140, 6, 3);
  ctx.fillStyle = '#52525B';
  ctx.fill();

  // Photo shutter flash overlay
  if (state.photoFlash > 0.02) {
    ctx.fillStyle = `rgba(255,255,255,${state.photoFlash * 0.65})`;
    ctx.fillRect(0, 0, width, height);
  }
}

function drawCameraView(
  ctx: CanvasRenderingContext2D,
  width: number,
  _height: number,
  pad: number,
  cardW: number,
  state: SharedDeviceState,
  mode: (typeof CAPTURE_MODES)[number],
  isEs: boolean,
  c: Record<string, string>
) {
  const connected = state.connectionStage === 'connected';
  const statusColor = state.isRecording
    ? c.REC_RED
    : connected
      ? c.SIGNAL_GREEN
      : c.MUTED;

  // 1. Cabecera compacta de conexión y cámara (actual CameraScreen.kt L238-360)
  let y = 74;
  roundRect(ctx, pad, y, cardW, 154, 24);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = c.BORDER;
  ctx.lineWidth = 1.5;
  ctx.stroke();

  // Tinted Bluetooth icon box (44dp rounded 14dp)
  roundRect(ctx, pad + 18, y + 18, 54, 54, 16);
  ctx.fillStyle = `${statusColor}24`;
  ctx.fill();
  ctx.fillStyle = statusColor;
  ctx.font = '700 22px "JetBrains Mono", monospace';
  ctx.textAlign = 'center';
  ctx.fillText('BT', pad + 45, y + 53);

  // Camera name & transport subtitle
  ctx.textAlign = 'left';
  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '700 22px Inter, system-ui, sans-serif';
  ctx.fillText(connected ? state.cameraName : isEs ? 'Sin cámara' : 'No camera', pad + 86, y + 42);
  ctx.fillStyle = c.MUTED;
  ctx.font = '400 15px Inter, system-ui, sans-serif';
  ctx.fillText(
    state.topology === 'companion' ? 'BLE Direct (BE80) · Companion' : 'BLE Direct (BE80)',
    pad + 86,
    y + 66
  );

  // Right StatusPill
  const statusText = state.isRecording
    ? isEs
      ? 'Grabando'
      : 'Recording'
    : connected
      ? isEs
        ? 'Conectada'
        : 'Connected'
      : isEs
        ? 'Desconectada'
        : 'Disconnected';
  drawPill(ctx, pad + cardW - 18, y + 45, statusText, statusColor);

  // Bottom action row: OutlinedButton("Disconnect") + Refresh icon button (or Connect + Wake)
  if (connected) {
    roundRect(ctx, pad + 18, y + 92, cardW - 96, 44, 16);
    ctx.fillStyle = 'transparent';
    ctx.fill();
    ctx.strokeStyle = c.BORDER;
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.fillStyle = c.ON_SURFACE;
    ctx.font = '600 16px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(isEs ? 'Desconectar' : 'Disconnect', pad + 18 + (cardW - 96) / 2, y + 120);

    // Refresh tonal icon button
    roundRect(ctx, pad + cardW - 66, y + 92, 48, 44, 16);
    ctx.fillStyle = c.SURFACE_VAR;
    ctx.fill();
    ctx.fillStyle = c.ON_SURFACE;
    ctx.font = '700 20px Inter, system-ui, sans-serif';
    ctx.fillText('↻', pad + cardW - 42, y + 121);
  } else {
    roundRect(ctx, pad + 18, y + 92, (cardW - 48) * 0.58, 44, 16);
    ctx.fillStyle = c.BRAND_BLUE;
    ctx.fill();
    ctx.fillStyle = '#FFFFFF';
    ctx.font = '600 16px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(isEs ? 'Conectar' : 'Connect', pad + 18 + ((cardW - 48) * 0.58) / 2, y + 120);

    const wakeX = pad + 30 + (cardW - 48) * 0.58;
    const wakeW = (cardW - 48) * 0.42;
    roundRect(ctx, wakeX, y + 92, wakeW, 44, 16);
    ctx.fillStyle = c.SURFACE_VAR;
    ctx.fill();
    ctx.fillStyle = c.ON_SURFACE;
    ctx.fillText(isEs ? 'Encender' : 'Wake', wakeX + wakeW / 2, y + 120);
  }

  // 2. Hero Shutter Deck Card (actual CameraScreen.kt L363-529)
  y = 246;
  const deckH = 382;
  roundRect(ctx, pad, y, cardW, deckH, 26);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = state.isRecording ? `${c.REC_RED}99` : c.BORDER;
  ctx.lineWidth = state.isRecording ? 2.5 : 1.5;
  ctx.stroke();

  // RecordingTimerHeader
  ctx.textAlign = 'center';
  ctx.font = '700 42px "JetBrains Mono", monospace';
  ctx.fillStyle = state.isRecording ? c.REC_RED : c.ON_SURFACE;
  ctx.fillText(state.isRecording ? formatHms(state.recordingSeconds) : '00:00:00', width / 2, y + 60);

  ctx.fillStyle = mode.accent;
  ctx.font = '600 15px Inter, system-ui, sans-serif';
  ctx.fillText(
    `${isEs ? mode.label.es : mode.label.en} · ${mode.resolution}`,
    width / 2,
    y + 88
  );

  // Horizontal ModePillChips inside Hero Shutter Deck
  const chipY = y + 110;
  const visibleModes = CAPTURE_MODES.slice(0, 5);
  const chipW = 76;
  const chipGap = 7;
  const startX = (width - (visibleModes.length * chipW + (visibleModes.length - 1) * chipGap)) / 2;
  visibleModes.forEach((m, idx) => {
    const cx = startX + idx * (chipW + chipGap);
    const isSel = idx === state.modeIndex;
    roundRect(ctx, cx, chipY, chipW, 34, 17);
    ctx.fillStyle = isSel ? `${m.accent}33` : c.SURFACE_VAR;
    ctx.fill();
    ctx.strokeStyle = isSel ? m.accent : 'transparent';
    ctx.lineWidth = isSel ? 2 : 1;
    ctx.stroke();
    ctx.fillStyle = isSel ? '#FFFFFF' : c.MUTED;
    ctx.font = '600 13px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(isEs ? m.shortLabel.es : m.shortLabel.en, cx + chipW / 2, chipY + 22);
  });

  // 3-Button Concentric Shutter Row: [Quick Photo]  [MobileShutterButton]  [Refresh]
  const btnCx = width / 2;
  const btnCy = y + 258;
  const btnR = state.recButtonPressed ? 66 : 72;
  const isPhoto = mode.kind === 'photo';

  // Left Quick Photo circular tonal button (52dp)
  ctx.beginPath();
  ctx.arc(btnCx - 134, btnCy, 32, 0, Math.PI * 2);
  ctx.fillStyle = c.SURFACE_VAR;
  ctx.fill();
  roundRect(ctx, btnCx - 148, btnCy - 10, 28, 20, 5);
  ctx.fillStyle = connected ? c.ON_SURFACE : c.MUTED;
  ctx.fill();
  ctx.beginPath();
  ctx.arc(btnCx - 134, btnCy, 5.5, 0, Math.PI * 2);
  ctx.fillStyle = c.SURFACE_VAR;
  ctx.fill();

  // Center MobileShutterButton
  ctx.beginPath();
  ctx.arc(btnCx, btnCy, btnR + 11, 0, Math.PI * 2);
  ctx.strokeStyle = state.isRecording
    ? c.REC_RED
    : connected
      ? isPhoto
        ? '#FFFFFF'
        : c.REC_RED
      : '#3F3F46';
  ctx.lineWidth = 4;
  ctx.stroke();

  ctx.beginPath();
  ctx.arc(btnCx, btnCy, btnR, 0, Math.PI * 2);
  ctx.fillStyle = !connected
    ? '#2E2E34'
    : state.isRecording
      ? '#241214'
      : isPhoto
        ? '#FFFFFF'
        : c.REC_RED;
  ctx.fill();

  if (state.isRecording) {
    roundRect(ctx, btnCx - 24, btnCy - 24, 48, 48, 11);
    ctx.fillStyle = c.REC_RED;
    ctx.fill();
  } else if (isPhoto) {
    roundRect(ctx, btnCx - 24, btnCy - 16, 48, 34, 8);
    ctx.fillStyle = '#09090B';
    ctx.fill();
    ctx.beginPath();
    ctx.arc(btnCx, btnCy + 1, 10, 0, Math.PI * 2);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();
  } else {
    ctx.fillStyle = connected ? '#FFFFFF' : '#71717A';
    ctx.font = '700 30px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('REC', btnCx, btnCy + 11);
  }

  // Right Quick Refresh circular tonal button (52dp)
  ctx.beginPath();
  ctx.arc(btnCx + 134, btnCy, 32, 0, Math.PI * 2);
  ctx.fillStyle = c.SURFACE_VAR;
  ctx.fill();
  ctx.fillStyle = connected ? c.ON_SURFACE : c.MUTED;
  ctx.font = '700 24px Inter, system-ui, sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText('↻', btnCx + 134, btnCy + 9);

  // Compact MicLevelMeter inside Hero Shutter Deck when recording (matches CameraScreen.kt L492-508)
  if (state.isRecording) {
    const meterX = pad + 18;
    const meterY = y + 334;
    const meterW = cardW - 36;
    roundRect(ctx, meterX, meterY, meterW, 34, 12);
    ctx.fillStyle = 'rgba(28,28,34,0.75)';
    ctx.fill();

    ctx.textAlign = 'left';
    ctx.fillStyle = c.REC_RED;
    ctx.font = '700 12px "JetBrains Mono", monospace';
    ctx.fillText('MIC · M4A', meterX + 12, meterY + 21);

    // Live animated level bars
    const barStart = meterX + 104;
    const barAreaW = meterW - 118;
    const bars = 16;
    const level = 0.45 + 0.45 * state.signalPulse;
    for (let i = 0; i < bars; i++) {
      const ratio = i / bars;
      const active = ratio < level;
      ctx.fillStyle = !active
        ? '#2C2C34'
        : ratio > 0.8
          ? c.REC_RED
          : ratio > 0.55
            ? c.SIM_AMBER
            : c.SIGNAL_GREEN;
      const bx = barStart + i * (barAreaW / bars);
      roundRect(ctx, bx, meterY + 11, barAreaW / bars - 3, 12, 3);
      ctx.fill();
    }
  } else {
    // Status caption at bottom of Hero Shutter Deck
    ctx.fillStyle = c.MUTED;
    ctx.font = '500 14px Inter, system-ui, sans-serif';
    ctx.fillText(
      connected
        ? `${state.batteryPct}% · ${state.storageGb} GB · ${state.rssiDbm} dBm`
        : isEs
          ? 'Conecta una cámara para comenzar'
          : 'Connect a camera to start',
      width / 2,
      y + 358
    );
  }

  // 3. Ajustes de captura Card (actual CameraScreen.kt L537-568)
  y = 646;
  roundRect(ctx, pad, y, cardW, 272, 24);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = c.BORDER;
  ctx.lineWidth = 1.5;
  ctx.stroke();

  ctx.textAlign = 'left';
  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '600 19px Inter, system-ui, sans-serif';
  ctx.fillText(isEs ? 'Ajustes de captura' : 'Capture Settings', pad + 20, y + 36);
  drawPill(ctx, pad + cardW - 18, y + 30, mode.resolution, c.BRAND_BLUE);

  // Resolution FilterChips
  ctx.fillStyle = c.MUTED;
  ctx.font = '500 14px Inter, system-ui, sans-serif';
  ctx.textAlign = 'left';
  ctx.fillText(isEs ? 'Resolución (vídeo 360)' : 'Resolution (360 video)', pad + 20, y + 76);

  const resOptions = ['5.7K 30', '5.7K 25', '4K 60', '4K 30'];
  resOptions.forEach((lbl, i) => {
    const rx = pad + 20 + i * 104;
    const ry = y + 90;
    const sel = i === 0;
    roundRect(ctx, rx, ry, 96, 36, 10);
    ctx.fillStyle = sel ? 'rgba(59,130,246,0.22)' : c.SURFACE_VAR;
    ctx.fill();
    ctx.strokeStyle = sel ? c.BRAND_BLUE : c.BORDER;
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.fillStyle = sel ? '#BFDBFE' : c.MUTED;
    ctx.font = '600 14px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(lbl, rx + 48, ry + 23);
  });

  // Self-timer FilterChips
  ctx.fillStyle = c.MUTED;
  ctx.font = '500 14px Inter, system-ui, sans-serif';
  ctx.textAlign = 'left';
  ctx.fillText(isEs ? 'Temporizador de foto' : 'Photo Self-Timer', pad + 20, y + 162);

  const timerOptions = ['Off', '3 s', '5 s', '10 s'];
  timerOptions.forEach((lbl, i) => {
    const tx = pad + 20 + i * 86;
    const ty = y + 176;
    const sel = i === 0;
    roundRect(ctx, tx, ty, 76, 36, 10);
    ctx.fillStyle = sel ? 'rgba(59,130,246,0.22)' : c.SURFACE_VAR;
    ctx.fill();
    ctx.strokeStyle = sel ? c.BRAND_BLUE : c.BORDER;
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.fillStyle = sel ? '#BFDBFE' : c.MUTED;
    ctx.font = '600 14px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(lbl, tx + 38, ty + 23);
  });

  // Telemetry mini-strip at bottom of card
  drawKV(
    ctx,
    pad + 20,
    pad + cardW - 20,
    y + 246,
    isEs ? 'Batería · SD' : 'Battery · Storage',
    connected ? `${state.batteryPct}% · ${state.storageGb} GB` : '—',
    c.MUTED,
    connected ? c.SIGNAL_GREEN : c.MUTED
  );
}

function drawScanView(
  ctx: CanvasRenderingContext2D,
  _width: number,
  _height: number,
  pad: number,
  cardW: number,
  state: SharedDeviceState,
  isEs: boolean,
  c: Record<string, string>
) {
  let y = 84;
  ctx.textAlign = 'left';
  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '700 28px "Space Grotesk", Inter, sans-serif';
  ctx.fillText(isEs ? 'Dispositivos BLE' : 'BLE Devices', pad + 4, y + 24);

  y += 56;
  // Scan status card
  roundRect(ctx, pad, y, cardW, 118, 24);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = c.BORDER;
  ctx.lineWidth = 1.5;
  ctx.stroke();

  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '600 20px Inter, system-ui, sans-serif';
  ctx.fillText(
    state.connectionStage === 'scanning'
      ? isEs
        ? 'Buscando cámaras Insta360...'
        : 'Scanning for Insta360 cameras...'
      : isEs
        ? '1 cámara detectada'
        : '1 camera discovered',
    pad + 22,
    y + 42
  );
  ctx.fillStyle = c.MUTED;
  ctx.font = '400 16px Inter, system-ui, sans-serif';
  ctx.fillText('GATT Service 0000BE80 · Direct Control', pad + 22, y + 74);

  // Progress bar
  roundRect(ctx, pad + 22, y + 92, cardW - 44, 6, 3);
  ctx.fillStyle = c.SURFACE_VAR;
  ctx.fill();
  const barPct =
    state.connectionStage === 'scanning'
      ? 0.42
      : state.connectionStage === 'found'
        ? 0.7
        : 1.0;
  roundRect(ctx, pad + 22, y + 92, (cardW - 44) * barPct, 6, 3);
  ctx.fillStyle = state.connectionStage === 'connected' ? c.SIGNAL_GREEN : c.BRAND_BLUE;
  ctx.fill();

  // Discovered Device Item
  if (state.connectionStage !== 'scanning') {
    y += 148;
    const isConnecting = state.connectionStage === 'connecting';
    const isConn = state.connectionStage === 'connected';
    roundRect(ctx, pad, y, cardW, 186, 26);
    ctx.fillStyle = isConn ? 'rgba(52,199,89,0.10)' : c.SURFACE;
    ctx.fill();
    ctx.strokeStyle = isConn ? c.SIGNAL_GREEN : isConnecting ? c.BRAND_BLUE : c.BORDER;
    ctx.lineWidth = 2;
    ctx.stroke();

    ctx.fillStyle = c.ON_SURFACE;
    ctx.font = '700 24px "Space Grotesk", Inter, sans-serif';
    ctx.textAlign = 'left';
    ctx.fillText(state.cameraName, pad + 24, y + 48);

    ctx.fillStyle = c.MUTED;
    ctx.font = '500 16px "JetBrains Mono", monospace';
    ctx.fillText(`RSSI ${state.rssiDbm} dBm · Direct BLE`, pad + 24, y + 80);

    drawPill(
      ctx,
      pad + cardW - 24,
      y + 42,
      isConn
        ? isEs
          ? 'Conectada'
          : 'Connected'
        : isConnecting
          ? isEs
            ? 'Enlazando...'
            : 'Connecting...'
          : isEs
            ? 'Detectada'
            : 'Found',
      isConn ? c.SIGNAL_GREEN : isConnecting ? c.SIM_AMBER : c.BRAND_BLUE
    );

    // Connect button
    roundRect(ctx, pad + 24, y + 112, cardW - 48, 50, 25);
    ctx.fillStyle = isConn ? c.SIGNAL_GREEN : c.BRAND_BLUE;
    ctx.fill();
    ctx.fillStyle = isConn ? '#052E16' : '#FFFFFF';
    ctx.font = '700 18px Inter, system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(
      isConn
        ? isEs
          ? '✓ Cámara vinculada'
          : '✓ Camera Connected'
        : isConnecting
          ? isEs
            ? 'Estableciendo GATT...'
            : 'Handshaking GATT...'
          : isEs
            ? 'Conectar a Insta360 X3'
            : 'Connect to Insta360 X3',
      pad + cardW / 2,
      y + 143
    );
  }
}

function drawActivityView(
  ctx: CanvasRenderingContext2D,
  _width: number,
  _height: number,
  pad: number,
  cardW: number,
  state: SharedDeviceState,
  isEs: boolean,
  c: Record<string, string>
) {
  let y = 84;
  // Session card (from OtherScreens.kt ActivityScreen)
  roundRect(ctx, pad, y, cardW, 340, 26);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = c.BORDER;
  ctx.lineWidth = 1.5;
  ctx.stroke();

  ctx.textAlign = 'left';
  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '700 22px Inter, system-ui, sans-serif';
  ctx.fillText(isEs ? 'Sesión GNSS #14' : 'GNSS Session #14', pad + 22, y + 38);
  drawPill(ctx, pad + cardW - 22, y + 31, isEs ? 'Grabando' : 'Recording', c.REC_RED);

  // 2x2 MetricTiles (Speed, Distance, Duration, Altitude)
  const tileW = (cardW - 58) / 2;
  const tileH = 112;
  const tiles = [
    {
      label: isEs ? 'Velocidad' : 'Speed',
      val: `${state.telemetry.speedKmh.toFixed(1)} km/h`,
      sub: `Max ${state.telemetry.maxSpeedKmh} km/h`,
      accent: c.PHOTO_CYAN,
    },
    {
      label: isEs ? 'Distancia' : 'Distance',
      val: `${state.telemetry.distanceKm.toFixed(2)} km`,
      sub: `${Math.round(state.telemetry.routeProgress * 640)} pts`,
      accent: c.SIGNAL_GREEN,
    },
    {
      label: isEs ? 'Duración' : 'Duration',
      val: formatHms(state.recordingSeconds),
      sub: 'GPX / CSV',
      accent: c.BRAND_BLUE,
    },
    {
      label: isEs ? 'Altitud' : 'Altitude',
      val: `${state.telemetry.altitudeM} m`,
      sub: '+265 m gain',
      accent: c.SIM_AMBER,
    },
  ];

  tiles.forEach((t, i) => {
    const col = i % 2;
    const row = Math.floor(i / 2);
    const tx = pad + 22 + col * (tileW + 14);
    const ty = y + 66 + row * (tileH + 14);
    roundRect(ctx, tx, ty, tileW, tileH, 18);
    ctx.fillStyle = 'rgba(28,28,34,0.8)';
    ctx.fill();

    ctx.textAlign = 'left';
    ctx.fillStyle = t.accent;
    ctx.font = '600 15px Inter, system-ui, sans-serif';
    ctx.fillText(t.label, tx + 14, ty + 28);

    ctx.fillStyle = c.ON_SURFACE;
    ctx.font = '700 24px "JetBrains Mono", monospace';
    ctx.fillText(t.val, tx + 14, ty + 64);

    ctx.fillStyle = c.MUTED;
    ctx.font = '500 14px Inter, system-ui, sans-serif';
    ctx.fillText(t.sub, tx + 14, ty + 92);
  });

  // GNSS Fix Card
  y += 362;
  roundRect(ctx, pad, y, cardW, 290, 26);
  ctx.fillStyle = c.SURFACE;
  ctx.fill();
  ctx.strokeStyle = c.BORDER;
  ctx.stroke();

  ctx.textAlign = 'left';
  ctx.fillStyle = c.ON_SURFACE;
  ctx.font = '700 20px Inter, system-ui, sans-serif';
  ctx.fillText(isEs ? 'Transmisión GNSS' : 'GNSS Stream → X3', pad + 22, y + 38);
  drawPill(
    ctx,
    pad + cardW - 22,
    y + 31,
    state.telemetry.gpsQuality === 'optimal' ? (isEs ? 'Óptimo' : 'Optimal') : isEs ? 'Buscando' : 'Searching',
    state.telemetry.gpsQuality === 'optimal' ? c.SIGNAL_GREEN : c.SIM_AMBER
  );

  drawKV(ctx, pad + 22, pad + cardW - 22, y + 86, isEs ? 'Coordenadas' : 'Coordinates', `${state.telemetry.lat}, ${state.telemetry.lon}`, c.MUTED, c.ON_SURFACE);
  drawKV(ctx, pad + 22, pad + cardW - 22, y + 126, isEs ? 'Satélites' : 'Satellites', `${state.telemetry.satellites} GNSS`, c.MUTED, c.SIGNAL_GREEN);
  drawKV(ctx, pad + 22, pad + cardW - 22, y + 166, isEs ? 'Precisión' : 'Accuracy', `±${state.telemetry.accuracyM} m`, c.MUTED, c.ON_SURFACE);
  drawKV(ctx, pad + 22, pad + cardW - 22, y + 206, isEs ? 'Frecuencia' : 'Stream Rate', '5 Hz → UPLOAD_GPS', c.MUTED, c.PHOTO_CYAN);
  drawKV(ctx, pad + 22, pad + cardW - 22, y + 246, isEs ? 'Exportación' : 'Export', 'GPX · CSV Ready', c.MUTED, c.SIM_AMBER);
}

function drawPill(
  ctx: CanvasRenderingContext2D,
  rightX: number,
  cy: number,
  text: string,
  color: string
) {
  ctx.font = '600 15px Inter, system-ui, sans-serif';
  const tw = ctx.measureText(text).width;
  const pw = tw + 34;
  roundRect(ctx, rightX - pw, cy - 15, pw, 30, 15);
  ctx.fillStyle = `${color}26`;
  ctx.fill();
  ctx.beginPath();
  ctx.arc(rightX - pw + 14, cy, 4.5, 0, Math.PI * 2);
  ctx.fillStyle = color;
  ctx.fill();
  ctx.fillStyle = color;
  ctx.textAlign = 'right';
  ctx.fillText(text, rightX - 12, cy + 5);
}

function drawKV(
  ctx: CanvasRenderingContext2D,
  leftX: number,
  rightX: number,
  y: number,
  k: string,
  v: string,
  kCol: string,
  vCol: string
) {
  ctx.textAlign = 'left';
  ctx.fillStyle = kCol;
  ctx.font = '400 17px Inter, system-ui, sans-serif';
  ctx.fillText(k, leftX, y);
  ctx.textAlign = 'right';
  ctx.fillStyle = vCol;
  ctx.font = '600 17px Inter, system-ui, sans-serif';
  ctx.fillText(v, rightX, y);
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
