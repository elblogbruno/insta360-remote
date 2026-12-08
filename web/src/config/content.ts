export type Locale = 'en' | 'es';

export type ConnectionTopology = 'phone-direct' | 'watch-direct' | 'companion';

export type CaptureModeId =
  | 'video'
  | 'video_hdr'
  | 'timelapse'
  | 'bullet'
  | 'photo'
  | 'photo_hdr'
  | 'night';

export interface CaptureModeDef {
  id: CaptureModeId;
  kind: 'video' | 'photo';
  subMode: number;
  label: { en: string; es: string };
  shortLabel: { en: string; es: string };
  resolution: string;
  accent: string;
}

/**
 * Exact 7 capture modes from app-wear WearUi.kt (WATCH_MODES) & app-mobile CameraScreen.kt
 */
export const CAPTURE_MODES: CaptureModeDef[] = [
  {
    id: 'video',
    kind: 'video',
    subMode: 0,
    label: { en: 'Video', es: 'Vídeo' },
    shortLabel: { en: 'Video', es: 'Vídeo' },
    resolution: '5.7K 30fps',
    accent: '#FF3B30',
  },
  {
    id: 'video_hdr',
    kind: 'video',
    subMode: 3,
    label: { en: 'Video HDR', es: 'Vídeo HDR' },
    shortLabel: { en: 'HDR', es: 'HDR' },
    resolution: '5.7K 30fps HDR',
    accent: '#FF7043',
  },
  {
    id: 'timelapse',
    kind: 'video',
    subMode: 2,
    label: { en: 'Timelapse', es: 'Timelapse' },
    shortLabel: { en: 'Timelapse', es: 'Timelapse' },
    resolution: '8K 0.5s',
    accent: '#FFB300',
  },
  {
    id: 'bullet',
    kind: 'video',
    subMode: 1,
    label: { en: 'Bullet Time', es: 'Bullet Time' },
    shortLabel: { en: 'Bullet', es: 'Bullet' },
    resolution: '4K 120fps',
    accent: '#CE93D8',
  },
  {
    id: 'photo',
    kind: 'photo',
    subMode: 0,
    label: { en: 'Photo', es: 'Foto' },
    shortLabel: { en: 'Photo', es: 'Foto' },
    resolution: '72MP 360°',
    accent: '#38BDF8',
  },
  {
    id: 'photo_hdr',
    kind: 'photo',
    subMode: 1,
    label: { en: 'Photo HDR', es: 'Foto HDR' },
    shortLabel: { en: 'Photo HDR', es: 'Foto HDR' },
    resolution: '18MP HDR',
    accent: '#26C6DA',
  },
  {
    id: 'night',
    kind: 'photo',
    subMode: 4,
    label: { en: 'Night', es: 'Noche' },
    shortLabel: { en: 'Night', es: 'Noche' },
    resolution: '18MP Low-Light',
    accent: '#9575CD',
  },
];

export const PALETTE = {
  obsidian: '#08090B',
  graphite: '#181A1E',
  white: '#FFFFFF',
  titanium: '#B5BAC4',
  signalYellow: '#FFD600',
  recRed: '#FF3B30',
  photoCyan: '#38BDF8',
  signalGreen: '#34C759',
  brandBlue: '#3B82F6',
  simAmber: '#FFB300',
} as const;

export const LINKS = {
  repo: 'https://github.com/elblogbruno/insta360-remote',
  releases: 'https://github.com/elblogbruno/insta360-remote/releases',
  wearGuide: 'https://github.com/elblogbruno/insta360-remote#wear-os-galaxy-watch-4-classic--rotating-bezel-mode-dial',
  compatibility: 'https://github.com/elblogbruno/insta360-remote/blob/main/docs/COMPATIBILITY.md',
  documentation: 'https://github.com/elblogbruno/insta360-remote/blob/main/docs/PROTOCOL.md',
  limitations: 'https://github.com/elblogbruno/insta360-remote/blob/main/docs/LIMITATIONS.md',
  privacy: '#privacy',
  kofi: 'https://ko-fi.com/brunomoya',
} as const;

export interface SceneBeat {
  id: string;
  index: number;
  start: number;
  end: number;
  eyebrow: { en: string; es: string };
  headline: { en: string[]; es: string[] };
  body: { en: string; es: string };
  alignment: 'left' | 'right' | 'center' | 'bottom-left';
  navLabel: { en: string; es: string };
}

export const SCENE_BEATS: SceneBeat[] = [
  {
    id: 'reveal',
    index: 0,
    start: 0.0,
    end: 0.12,
    eyebrow: { en: 'InstaRemote · Android & Wear OS', es: 'InstaRemote · Android y Wear OS' },
    headline: {
      en: ['Your camera.', 'Under your control.'],
      es: ['Tu cámara.', 'Bajo tu control.'],
    },
    body: {
      en: 'Turn your Android phone or Wear OS smartwatch into a GPS remote for your Insta360.',
      es: 'Convierte tu teléfono Android o smartwatch Wear OS en un mando remoto GPS para tu Insta360.',
    },
    alignment: 'left',
    navLabel: { en: 'Overview', es: 'Inicio' },
  },
  {
    id: 'connect',
    index: 1,
    start: 0.12,
    end: 0.24,
    eyebrow: { en: '02 · Bluetooth LE Direct', es: '02 · Bluetooth LE Directo' },
    headline: {
      en: ['Connected in seconds.'],
      es: ['Conectada en segundos.'],
    },
    body: {
      en: 'No extra remote. Just your phone and your camera.',
      es: 'Sin mandos adicionales. Solo tu teléfono y tu cámara.',
    },
    alignment: 'right',
    navLabel: { en: 'Connect', es: 'Conexión' },
  },
  {
    id: 'record',
    index: 2,
    start: 0.24,
    end: 0.38,
    eyebrow: { en: '03 · Synchronized Control', es: '03 · Control Sincronizado' },
    headline: {
      en: ['Press record.', 'From anywhere within reach.'],
      es: ['Pulsa grabar.', 'Sin tocar la cámara.'],
    },
    body: {
      en: 'Start recording, capture photos and switch shooting modes without touching your camera.',
      es: 'Inicia grabaciones, haz fotos y cambia de modo de captura sin tocar tu cámara.',
    },
    alignment: 'left',
    navLabel: { en: 'Capture', es: 'Captura' },
  },
  {
    id: 'gps',
    index: 3,
    start: 0.38,
    end: 0.52,
    eyebrow: { en: '04 · Live GNSS Streaming', es: '04 · Telemetría GNSS en Vivo' },
    headline: {
      en: ['More than a video.'],
      es: ['Más que un vídeo.'],
    },
    body: {
      en: 'Capture the speed, elevation and route behind every adventure with real-time GPS telemetry streamed directly to your camera and exportable as GPX & CSV.',
      es: 'Registra la velocidad, altitud y ruta de cada aventura con telemetría GPS transmitida en tiempo real a tu cámara y exportable en GPX y CSV.',
    },
    alignment: 'bottom-left',
    navLabel: { en: 'Telemetry', es: 'Telemetría' },
  },
  {
    id: 'watch-reveal',
    index: 4,
    start: 0.52,
    end: 0.65,
    eyebrow: { en: '05 · Wear OS Native', es: '05 · Wear OS Nativo' },
    headline: {
      en: ['Meet your new remote.'],
      es: ['Conoce tu nuevo mando.'],
    },
    body: {
      en: 'Your Insta360 controls, right on your wrist. Works on any Wear OS 3+ smartwatch — with touch controls, crown, or rotating bezel.',
      es: 'Los controles de tu Insta360, directamente en tu muñeca. Funciona en cualquier smartwatch Wear OS 3+, con pantalla táctil, corona o bisel giratorio.',
    },
    alignment: 'right',
    navLabel: { en: 'Wear OS', es: 'Wear OS' },
  },
  {
    id: 'bezel',
    index: 5,
    start: 0.65,
    end: 0.78,
    eyebrow: { en: '06 · Rotating Bezel Dial', es: '06 · Bisel Giratorio' },
    headline: {
      en: ['Turn.', 'Select.', 'Capture.'],
      es: ['Gira.', 'Elige.', 'Captura.'],
    },
    body: {
      en: 'Rotate the bezel, spin the crown, or simply tap the on-screen arrows on any Wear OS 3+ watch. One tap to capture.',
      es: 'Gira el bisel, la corona o simplemente toca las flechas en pantalla en cualquier reloj Wear OS 3+. Un toque para capturar.',
    },
    alignment: 'left',
    navLabel: { en: 'Bezel', es: 'Bisel' },
  },
  {
    id: 'modes',
    index: 6,
    start: 0.78,
    end: 0.89,
    eyebrow: { en: '07 · Three Topologies', es: '07 · Tres Modos de Conexión' },
    headline: {
      en: ['Your setup. Your rules.'],
      es: ['Tu equipo. Tus reglas.'],
    },
    body: {
      en: 'Connect directly from your phone or watch, or use both together.',
      es: 'Conecta directamente desde el móvil o el reloj, o utiliza ambos en modo Companion.',
    },
    alignment: 'center',
    navLabel: { en: 'Modes', es: 'Modos' },
  },
  {
    id: 'adventure',
    index: 7,
    start: 0.89,
    end: 0.95,
    eyebrow: { en: '08 · Built for the Adventure', es: '08 · Pensado para la Aventura' },
    headline: {
      en: ['Stay in the moment.'],
      es: ['Quédate en el momento.'],
    },
    body: {
      en: 'Less reaching for your camera. More capturing what matters.',
      es: 'Menos buscar la cámara. Más capturar lo que importa.',
    },
    alignment: 'bottom-left',
    navLabel: { en: 'Action', es: 'Acción' },
  },
  {
    id: 'finale',
    index: 8,
    start: 0.95,
    end: 1.0,
    eyebrow: { en: 'Your camera. Your wrist. Your adventure.', es: 'Tu cámara. Tu muñeca. Tu aventura.' },
    headline: {
      en: ['Everything connected.', 'Nothing in your way.'],
      es: ['Todo conectado.', 'Nada en tu camino.'],
    },
    body: {
      en: 'The independent GPS remote for your Insta360.',
      es: 'El mando remoto GPS independiente para tu Insta360.',
    },
    alignment: 'center',
    navLabel: { en: 'Get It', es: 'Descargar' },
  },
];

export const TOPOLOGY_INFO: Record<
  ConnectionTopology,
  {
    label: { en: string; es: string };
    badge: { en: string; es: string };
    summary: { en: string; es: string };
    gpsSource: { en: string; es: string };
  }
> = {
  'phone-direct': {
    label: { en: 'Phone Direct', es: 'Teléfono Directo' },
    badge: { en: 'BLE Direct + Phone GPS', es: 'BLE Directo + GPS Móvil' },
    summary: {
      en: 'Your Android phone connects directly to the Insta360 X3 over BLE and streams live GNSS coordinates.',
      es: 'Tu teléfono Android se conecta directamente a la Insta360 X3 por BLE y transmite coordenadas GNSS en vivo.',
    },
    gpsSource: { en: 'Phone GNSS', es: 'GNSS del teléfono' },
  },
  'watch-direct': {
    label: { en: 'Watch Direct', es: 'Reloj Directo' },
    badge: { en: 'Phone-Free · Watch GPS', es: 'Sin Teléfono · GPS Reloj' },
    summary: {
      en: 'Leave your phone behind. Your Wear OS watch connects directly to the Insta360 and uses its own built-in GPS.',
      es: 'Deja el móvil atrás. Tu reloj Wear OS se conecta directamente a la Insta360 y usa su propio GPS integrado.',
    },
    gpsSource: { en: 'Watch GNSS', es: 'GNSS del reloj' },
  },
  companion: {
    label: { en: 'Companion Mode', es: 'Modo Companion' },
    badge: { en: 'Watch → Phone → X3', es: 'Reloj → Móvil → X3' },
    summary: {
      en: 'Control from your wrist via Wear OS Data Layer while your phone maintains the BLE link and high-accuracy GPS stream.',
      es: 'Controla desde tu muñeca vía Wear OS Data Layer mientras tu teléfono mantiene el enlace BLE y el flujo GPS.',
    },
    gpsSource: { en: 'Phone GNSS via Sync', es: 'GNSS móvil vía Sync' },
  },
};

export interface AdventureContextItem {
  id: string;
  tag: { en: string; es: string };
  title: { en: string; es: string };
  detail: { en: string; es: string };
  mountPos: { en: string; es: string };
  speed: string;
  elevation: string;
}

export const ADVENTURE_CONTEXTS: AdventureContextItem[] = [
  {
    id: 'helmet',
    tag: { en: 'MTB · Helmet Mount', es: 'MTB · Casco' },
    title: { en: 'Hands on the bars', es: 'Manos en el manillar' },
    detail: {
      en: 'Camera locked on your helmet. One bezel twist and tap on your wrist starts 5.7K recording with GPS speed.',
      es: 'Cámara fijada en el casco. Un giro de bisel y un toque en tu muñeca inician 5.7K con velocidad GPS.',
    },
    mountPos: { en: 'Helmet Top · 1.8m', es: 'Casco · 1.8m' },
    speed: '38.4 km/h',
    elevation: '1,420 m',
  },
  {
    id: 'selfie',
    tag: { en: '360° · Invisible Stick', es: '360° · Palo Invisible' },
    title: { en: 'Extended out of reach', es: 'Extendida fuera de alcance' },
    detail: {
      en: 'Camera 3 meters above you on a carbon selfie stick. Switch from Video to Photo HDR without collapsing the pole.',
      es: 'Cámara a 3 metros en un palo selfie de carbono. Cambia de Vídeo a Foto HDR sin recoger el bastón.',
    },
    mountPos: { en: '3m Carbon Pole', es: 'Palo Carbono 3m' },
    speed: '14.2 km/h',
    elevation: '1,890 m',
  },
  {
    id: 'moto',
    tag: { en: 'Moto · Tail / Bar Mount', es: 'Moto · Manillar / Colin' },
    title: { en: 'Glove-friendly control', es: 'Control con guantes' },
    detail: {
      en: 'Wake-on-BLE powers on a rear-mounted X3 and streams route telemetry straight from your phone or watch.',
      es: 'Wake-on-BLE enciende una X3 montada atrás y transmite la telemetría de ruta desde tu móvil o reloj.',
    },
    mountPos: { en: 'Rear Tail Mount', es: 'Soporte Trasero' },
    speed: '76.0 km/h',
    elevation: '1,115 m',
  },
  {
    id: 'hike',
    tag: { en: 'Alpine · Watch Direct', es: 'Senderismo · Reloj Directo' },
    title: { en: 'Phone stays packed', es: 'El móvil en la mochila' },
    detail: {
      en: 'Watch Direct links straight to the X3 with built-in smartwatch GPS and exports your full hike to GPX & CSV.',
      es: 'Reloj Directo conecta con la X3 usando el GPS del reloj y exporta tu recorrido completo en GPX y CSV.',
    },
    mountPos: { en: 'Backpack Strap', es: 'Correa Mochila' },
    speed: '5.1 km/h',
    elevation: '2,340 m',
  },
];

export const FAQ_ITEMS: Array<{
  q: { en: string; es: string };
  a: { en: string; es: string };
}> = [
  {
    q: {
      en: 'Which Insta360 cameras and features are verified?',
      es: '¿Qué cámaras Insta360 y funciones están verificadas?',
    },
    a: {
      en: 'InstaRemote is designed around the Insta360 X3 using Direct BLE (BE80) and GPS Remote emulation (CE80). Wake-on-BLE, resolution/FPS readback, and CE80 shutter/mode/power commands are documented on X3; several Direct BLE commands are verified on ONE RS / One R / X5 and pending full physical X3 validation (see docs/COMPATIBILITY.md).',
      es: 'InstaRemote está diseñada para la Insta360 X3 mediante BLE Directo (BE80) y emulación de mando GPS (CE80). Wake-on-BLE, resolución/FPS y disparos CE80 están documentados en X3; varios comandos directos están verificados en ONE RS / One R / X5 y pendientes de validación física completa en X3 (ver docs/COMPATIBILITY.md).',
    },
  },
  {
    q: {
      en: 'Does InstaRemote edit video or burn telemetry overlays onto footage?',
      es: '¿InstaRemote edita vídeo o incrusta gráficos de telemetría en la app?',
    },
    a: {
      en: 'No. InstaRemote streams live GNSS coordinates to the camera during recording so compatible Insta360 workflows can use embedded GPS data, and saves your route locally for GPX and CSV export.',
      es: 'No. InstaRemote transmite coordenadas GNSS en tiempo real a la cámara durante la grabación para su uso posterior en vídeos compatibles de Insta360, y guarda tu recorrido para exportarlo en GPX y CSV.',
    },
  },
  {
    q: {
      en: 'Do I need my phone nearby when using a Wear OS smartwatch?',
      es: '¿Necesito llevar el teléfono cerca al usar un reloj Wear OS?',
    },
    a: {
      en: 'Not in Watch Direct mode. Your Wear OS 3+ watch connects directly to the camera over BLE and streams its own built-in GPS. If you prefer to save watch battery, Companion Mode routes control through your phone.',
      es: 'No en modo Watch Direct. Tu reloj Wear OS 3+ se conecta directamente a la cámara por BLE usando su propio GPS. Si prefieres ahorrar batería en el reloj, el modo Companion controla la cámara a través del teléfono.',
    },
  },
  {
    q: {
      en: 'Do I need a smartwatch with a rotating bezel or crown?',
      es: '¿Necesito un reloj con bisel giratorio o corona para usarlo?',
    },
    a: {
      en: 'No. InstaRemote works on any Wear OS 3+ smartwatch, even without a physical bezel or rotating crown — you can switch all 7 shooting modes directly using the on-screen touch arrows (< and >). If your watch does have a rotating bezel or crown (such as the Samsung Galaxy Watch4 Classic), rotary control with haptic ticks works automatically.',
      es: 'No. InstaRemote funciona en cualquier smartwatch con Wear OS 3+, aunque no tenga bisel giratorio ni corona física: puedes cambiar entre los 7 modos tocando directamente las flechas (< y >) en la pantalla táctil. Si tu reloj sí tiene bisel o corona (como el Samsung Galaxy Watch4 Classic), también soporta giro con respuesta háptica.',
    },
  },
  {
    q: {
      en: 'Can I record external microphone audio synced to my Insta360 video?',
      es: '¿Puedo grabar audio con el micrófono del móvil o uno externo sincronizado con el vídeo?',
    },
    a: {
      en: 'Yes. InstaRemote includes a synchronized AAC audio recorder (48 kHz, 128 kbps .m4a) that automatically starts and stops with camera recording confirmation. You can choose your phone’s built-in mic, a USB-C / wired lavalier mic, or a Bluetooth headset/helmet intercom, monitor live input levels, and export the saved audio track from History.',
      es: 'Sí. InstaRemote incluye un grabador de audio AAC sincronizado (48 kHz, 128 kbps .m4a) que arranca y se detiene automáticamente al confirmarse la grabación de la cámara. Puedes elegir el micrófono del teléfono, un micrófono USB-C / de solapa o auriculares/intercomunicador Bluetooth, ver el vúmetro en vivo y exportar el audio guardado desde el Historial.',
    },
  },
  {
    q: {
      en: 'How do I install InstaRemote?',
      es: '¿Cómo puedo instalar InstaRemote?',
    },
    a: {
      en: 'InstaRemote is open-source on GitHub. Download available APK builds from the GitHub repository or build both app-mobile and app-wear from source using Android Studio (Android 11+ / Wear OS 3+).',
      es: 'InstaRemote es código abierto en GitHub. Descarga los APK disponibles desde el repositorio de GitHub o compila app-mobile y app-wear desde el código fuente con Android Studio (Android 11+ / Wear OS 3+).',
    },
  },
];
