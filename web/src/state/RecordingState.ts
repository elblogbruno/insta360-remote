import { CAPTURE_MODES, ConnectionTopology, Locale } from '../config/content';

export type PhoneView = 'camera' | 'scan' | 'activity';
export type ConnectionStage = 'disconnected' | 'scanning' | 'found' | 'connecting' | 'connected';

export interface TelemetryData {
  speedKmh: number;
  maxSpeedKmh: number;
  altitudeM: number;
  distanceKm: number;
  satellites: number;
  accuracyM: number;
  lat: number;
  lon: number;
  gpsActive: boolean;
  gpsQuality: 'off' | 'searching' | 'good' | 'optimal';
  routeProgress: number; // 0..1
}

export interface SharedDeviceState {
  scrollProgress: number;
  sceneIndex: number;
  locale: Locale;

  // Connection
  connectionStage: ConnectionStage;
  topology: ConnectionTopology;
  cameraName: string;
  rssiDbm: number;
  batteryPct: number;
  storageGb: number;
  signalPulse: number; // 0..1 wave pulse when connecting/streaming

  // Capture mode & recording (SINGLE SOURCE OF TRUTH across Phone, Watch, X3)
  modeIndex: number; // 0..6 into CAPTURE_MODES
  isRecording: boolean;
  recordingSeconds: number;
  recButtonPressed: boolean;
  photoFlash: number; // 0..1 shutter flash intensity
  bezelAngleRad: number; // physical bezel rotation angle in radians

  // Phone UI tab
  phoneView: PhoneView;

  // GNSS Telemetry
  telemetry: TelemetryData;

  // Interactive demo state
  interactiveActive: boolean;
}

export interface InteractiveOverrides {
  bezelDemoActive: boolean;
  modeIndex: number;
  isRecording: boolean;
  recordingSeconds: number;
  photoFlash: number;
  bezelAngleRad: number;
  topology: ConnectionTopology | null;
}

export const INITIAL_OVERRIDES: InteractiveOverrides = {
  bezelDemoActive: false,
  modeIndex: 0,
  isRecording: false,
  recordingSeconds: 0,
  photoFlash: 0,
  bezelAngleRad: 0,
  topology: null,
};

function clamp01(v: number): number {
  return Math.max(0, Math.min(1, v));
}

function remap(v: number, a: number, b: number): number {
  if (b === a) return 0;
  return clamp01((v - a) / (b - a));
}

export function getSceneIndex(p: number): number {
  if (p < 0.12) return 0;
  if (p < 0.24) return 1;
  if (p < 0.38) return 2;
  if (p < 0.52) return 3;
  if (p < 0.65) return 4;
  if (p < 0.78) return 5;
  if (p < 0.89) return 6;
  if (p < 0.95) return 7;
  return 8;
}

/**
 * Deterministic master state machine driven by scroll progress p in [0, 1],
 * with clean handoff to interactive controls in Scene 06 (Watch Bezel) & Scene 07 (Modes).
 */
export function computeDeviceState(
  p: number,
  locale: Locale,
  overrides: InteractiveOverrides,
  clockSec: number
): SharedDeviceState {
  const sceneIndex = getSceneIndex(p);

  let connectionStage: ConnectionStage = 'connected';
  let topology: ConnectionTopology = 'phone-direct';
  let phoneView: PhoneView = 'camera';
  let modeIndex = 0; // Video
  let isRecording = false;
  let recordingSeconds = 0;
  let recButtonPressed = false;
  let photoFlash = 0;
  let signalPulse = 0;
  let bezelAngleRad = 0;

  let gpsActive = false;
  let gpsQuality: TelemetryData['gpsQuality'] = 'off';
  let routeProgress = 0;
  let speedKmh = 0;
  let altitudeM = 1420;
  let distanceKm = 0;

  // SCENE 01 (0.00 - 0.12): Product reveal
  if (p < 0.12) {
    connectionStage = 'disconnected';
    phoneView = 'camera';
    modeIndex = 0;
  }
  // SCENE 02 (0.12 - 0.24): BLE Scan & Connect
  else if (p < 0.24) {
    const t = remap(p, 0.12, 0.24);
    phoneView = t < 0.84 ? 'scan' : 'camera';
    if (t < 0.25) {
      connectionStage = 'scanning';
    } else if (t < 0.52) {
      connectionStage = 'found';
    } else if (t < 0.72) {
      connectionStage = 'connecting';
      signalPulse = remap(t, 0.52, 0.72);
    } else {
      connectionStage = 'connected';
      signalPulse = 1 - remap(t, 0.72, 1.0) * 0.4;
    }
  }
  // SCENE 03 (0.24 - 0.38): Synchronized Record -> Stop -> Photo -> Capture
  else if (p < 0.38) {
    const t = remap(p, 0.24, 0.38);
    connectionStage = 'connected';
    phoneView = 'camera';
    if (t < 0.14) {
      modeIndex = 0;
      recButtonPressed = t > 0.08;
      isRecording = false;
    } else if (t < 0.62) {
      modeIndex = 0;
      isRecording = true;
      recordingSeconds = Math.floor(remap(t, 0.14, 0.62) * 14) + 1;
      signalPulse = 0.5 + 0.5 * Math.sin(clockSec * 4);
    } else if (t < 0.74) {
      modeIndex = 0;
      isRecording = false;
      recordingSeconds = 0;
    } else if (t < 0.86) {
      modeIndex = 4; // Photo
      isRecording = false;
    } else {
      modeIndex = 4; // Photo capture!
      isRecording = false;
      const flashT = remap(t, 0.86, 0.96);
      photoFlash = flashT < 0.3 ? flashT / 0.3 : Math.max(0, 1 - (flashT - 0.3) / 0.7);
      recButtonPressed = flashT < 0.25;
    }
  }
  // SCENE 04 (0.38 - 0.52): Outdoor Adventure + Real-Time GNSS Telemetry
  else if (p < 0.52) {
    const t = remap(p, 0.38, 0.52);
    connectionStage = 'connected';
    phoneView = 'activity';
    modeIndex = 0;
    isRecording = true;
    recordingSeconds = 18 + Math.floor(t * 142);
    gpsActive = true;
    gpsQuality = t < 0.12 ? 'searching' : 'optimal';
    routeProgress = t;
    speedKmh = 26.4 + Math.sin(t * Math.PI * 2.2) * 11.8 + t * 8.2;
    altitudeM = Math.round(1380 + t * 265 + Math.sin(t * Math.PI * 3) * 18);
    distanceKm = +(t * 4.82).toFixed(2);
    signalPulse = 0.5 + 0.5 * Math.sin(clockSec * 5);
  }
  // SCENE 05 (0.52 - 0.65): Meet Galaxy Watch4 Classic
  else if (p < 0.65) {
    connectionStage = 'connected';
    topology = 'watch-direct';
    modeIndex = 0;
    isRecording = false;
    gpsActive = true;
    gpsQuality = 'optimal';
  }
  // SCENE 06 (0.65 - 0.78): Turn. Select. Capture. (Physical Bezel Macro)
  else if (p < 0.78) {
    connectionStage = 'connected';
    topology = 'watch-direct';
    gpsActive = true;
    gpsQuality = 'optimal';
    if (overrides.bezelDemoActive) {
      modeIndex = overrides.modeIndex;
      isRecording = overrides.isRecording;
      recordingSeconds = overrides.recordingSeconds;
      photoFlash = overrides.photoFlash;
      bezelAngleRad = overrides.bezelAngleRad;
    } else {
      const t = remap(p, 0.65, 0.78);
      // Step mechanically through all 7 modes!
      const rawStep = t * 6.4;
      const stepIdx = Math.min(CAPTURE_MODES.length - 1, Math.floor(rawStep));
      const frac = rawStep - Math.floor(rawStep);
      // Mechanical detent snap easing (crisp click into each notch)
      const detent = frac < 0.25 ? (frac / 0.25) * (frac / 0.25) * 0.25 : 0.25 + (1 - Math.pow(1 - (frac - 0.25) / 0.75, 3)) * 0.75;
      modeIndex = stepIdx;
      const stepAngle = (Math.PI * 2) / CAPTURE_MODES.length;
      bezelAngleRad = (stepIdx + Math.min(1, detent) * 0.12) * stepAngle;
      // Brief rec preview at end of bezel sweep
      if (t > 0.92) {
        modeIndex = 0;
        isRecording = true;
        recordingSeconds = 3;
      }
    }
  }
  // SCENE 07 (0.78 - 0.89): Leave your phone behind (3 Topologies)
  else if (p < 0.89) {
    connectionStage = 'connected';
    gpsActive = true;
    gpsQuality = 'optimal';
    if (overrides.topology) {
      topology = overrides.topology;
    } else {
      const t = remap(p, 0.78, 0.89);
      if (t < 0.34) topology = 'phone-direct';
      else if (t < 0.68) topology = 'watch-direct';
      else topology = 'companion';
    }
    modeIndex = 0;
    isRecording = true;
    recordingSeconds = 42 + Math.floor(clockSec % 60);
    signalPulse = 0.5 + 0.5 * Math.sin(clockSec * 4.5);
  }
  // SCENE 08 (0.89 - 0.95): Built for the adventure
  else if (p < 0.95) {
    const t = remap(p, 0.89, 0.95);
    connectionStage = 'connected';
    topology = t > 0.65 ? 'watch-direct' : 'companion';
    modeIndex = t > 0.35 && t < 0.55 ? 5 : 0; // Photo HDR briefly on selfie stick
    isRecording = modeIndex === 0;
    recordingSeconds = 112 + Math.floor(t * 25);
    gpsActive = true;
    gpsQuality = 'optimal';
    speedKmh = 38.4;
    altitudeM = 1890;
    distanceKm = 6.4;
  }
  // SCENE 09 (0.95 - 1.00): Final Product Shot
  else {
    connectionStage = 'connected';
    topology = 'companion';
    modeIndex = 0;
    isRecording = true;
    recordingSeconds = 184 + Math.floor(clockSec % 30);
    gpsActive = true;
    gpsQuality = 'optimal';
    signalPulse = 0.5 + 0.5 * Math.sin(clockSec * 3.5);
  }

  return {
    scrollProgress: p,
    sceneIndex,
    locale,
    connectionStage,
    topology,
    cameraName: 'X3 9D4EAA',
    rssiDbm: -52,
    batteryPct: 84,
    storageGb: 118.4,
    signalPulse,
    modeIndex,
    isRecording,
    recordingSeconds,
    recButtonPressed,
    photoFlash,
    bezelAngleRad,
    phoneView,
    telemetry: {
      speedKmh: +speedKmh.toFixed(1),
      maxSpeedKmh: 46.8,
      altitudeM,
      distanceKm,
      satellites: gpsQuality === 'searching' ? 5 : 14,
      accuracyM: gpsQuality === 'searching' ? 12.4 : 2.1,
      lat: +(40.7892 + routeProgress * 0.0145).toFixed(6),
      lon: +(-3.9814 + routeProgress * 0.0192).toFixed(6),
      gpsActive,
      gpsQuality,
      routeProgress,
    },
    interactiveActive: overrides.bezelDemoActive && sceneIndex === 5,
  };
}

export function formatHms(totalSec: number): string {
  const s = Math.max(0, Math.floor(totalSec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}
