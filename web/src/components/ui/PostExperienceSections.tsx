import { useState } from 'react';
import { FAQ_ITEMS, LINKS, Locale } from '../../config/content';
import { WakeOnBleSection } from './WakeOnBleSection';

interface PostExperienceSectionsProps {
  locale: Locale;
}

type MicSourceId = 'builtin' | 'usbc' | 'bluetooth';

const MIC_SOURCES: Array<{
  id: MicSourceId;
  label: { en: string; es: string };
  deviceName: { en: string; es: string };
  spec: string;
  useCase: { en: string; es: string };
  levels: number[];
}> = [
  {
    id: 'builtin',
    label: { en: 'Phone Mic', es: 'Micrófono del móvil' },
    deviceName: { en: 'Built-in Android Microphone', es: 'Micrófono integrado del teléfono' },
    spec: 'AAC · 48 kHz · 128 kbps (.m4a)',
    useCase: {
      en: 'Keep your phone in a chest pocket or mount to capture clear voice commentary away from wind-exposed camera mics.',
      es: 'Lleva el teléfono protegido en el bolsillo o soporte para grabar tu voz con claridad lejos del viento de la cámara.',
    },
    levels: [24, 48, 66, 82, 58, 72, 90, 64, 42, 76, 84, 52, 68, 79, 44, 60, 74, 38],
  },
  {
    id: 'usbc',
    label: { en: 'USB-C / Lavalier', es: 'USB-C / Solapa' },
    deviceName: { en: 'USB-C External / Wired Lavalier', es: 'Micrófono USB-C / Solapa externo' },
    spec: 'Hot-plug AudioDeviceCallback · 48 kHz .m4a',
    useCase: {
      en: 'Plug any USB-C wireless receiver, shotgun, or wired lavalier into your Android phone. InstaRemote detects it automatically with live VU metering.',
      es: 'Conecta cualquier receptor inalámbrico USB-C o micrófono de solapa al móvil. InstaRemote lo detecta al instante con vúmetro en vivo.',
    },
    levels: [34, 62, 78, 92, 84, 70, 88, 95, 72, 60, 86, 91, 76, 68, 82, 74, 58, 46],
  },
  {
    id: 'bluetooth',
    label: { en: 'Bluetooth / Intercom', es: 'Bluetooth / Intercom' },
    deviceName: { en: 'Bluetooth Headset / Helmet Intercom', es: 'Auriculares / Intercomunicador BT' },
    spec: 'BT SCO Input · Auto-synced .m4a',
    useCase: {
      en: 'Ideal for motovlogging and cycling: record voice straight from your helmet Bluetooth intercom while the Insta360 X3 stays mounted outside.',
      es: 'Ideal para motovlog y ciclismo: graba tu voz directamente desde el intercomunicador Bluetooth del casco mientras la X3 va montada fuera.',
    },
    levels: [20, 42, 58, 74, 62, 50, 78, 68, 44, 64, 72, 56, 48, 70, 52, 62, 46, 32],
  },
];

/**
 * Semantic HTML post-scroll section for SEO, synchronized audio showcase,
 * verified compatibility transparency, real screenshots gallery, compact FAQ,
 * privacy note, and independent app disclaimer.
 */
export function PostExperienceSections({ locale }: PostExperienceSectionsProps) {
  const isEs = locale === 'es';
  const [openFaq, setOpenFaq] = useState<number | null>(0);
  const [activeMicId, setActiveMicId] = useState<MicSourceId>('usbc');
  const activeMic = MIC_SOURCES.find((m) => m.id === activeMicId) ?? MIC_SOURCES[0];

  return (
    <section className="post-experience" id="details">
      {/* Interactive Wake-on-BLE (Power On from Off) Showcase */}
      <WakeOnBleSection locale={locale} />

      {/* Synchronized External & Phone Audio Recording Showcase */}
      <div className="section-container" id="synced-audio">
        <div className="section-header">
          <span className="eyebrow">
            {isEs ? 'AUDIO SINCRONIZADO · AAC 48 KHZ' : 'SYNCHRONIZED AUDIO · AAC 48 KHZ'}
          </span>
          <h2>
            {isEs
              ? 'Tu micrófono. Sincronizado con tu vídeo.'
              : 'Any mic on your phone. Synced to your video.'}
          </h2>
          <p>
            {isEs
              ? 'Utiliza el micrófono integrado de tu Android o cualquier micrófono externo conectado (USB-C, solapa o intercomunicador Bluetooth). InstaRemote inicia y detiene la grabación de audio automáticamente al confirmarse la grabación de la cámara y guarda el archivo .m4a en la app, alineado con tu vídeo.'
              : 'Use your Android phone’s built-in mic or any connected external microphone (USB-C, lavalier, or Bluetooth helmet intercom). InstaRemote automatically starts and stops audio recording on camera confirmation and saves the .m4a track inside the app, synchronized with your video.'}
          </p>
        </div>

        <div className="audio-showcase">
          <div className="audio-source-tabs" role="tablist" aria-label="Microphone sources">
            {MIC_SOURCES.map((src) => (
              <button
                key={src.id}
                type="button"
                role="tab"
                aria-selected={src.id === activeMicId}
                className={`audio-source-tab ${src.id === activeMicId ? 'is-active' : ''}`}
                onClick={() => setActiveMicId(src.id)}
              >
                {isEs ? src.label.es : src.label.en}
              </button>
            ))}
          </div>

          <div className="audio-sync-board">
            <div className="audio-sync-meta">
              <div>
                <span className="audio-device-tag">
                  {isEs ? activeMic.deviceName.es : activeMic.deviceName.en}
                </span>
                <p className="audio-usecase">
                  {isEs ? activeMic.useCase.es : activeMic.useCase.en}
                </p>
              </div>
              <span className="audio-spec-pill">{activeMic.spec}</span>
            </div>

            {/* Dual Synchronized Timeline: X3 Video + Saved App Audio */}
            <div className="sync-tracks">
              <div className="sync-track">
                <div className="sync-track-head">
                  <span className="track-badge track-badge--video">INSTA360 X3</span>
                  <span className="track-meta">5.7K 30fps · REC Confirmed</span>
                </div>
                <div className="video-track-bar">
                  <span className="sync-marker sync-marker--start">START</span>
                  <div className="video-track-fill" />
                  <span className="sync-marker sync-marker--end">STOP</span>
                </div>
              </div>

              <div className="sync-track">
                <div className="sync-track-head">
                  <span className="track-badge track-badge--audio">INSTAREMOTE AUDIO</span>
                  <span className="track-meta">
                    {isEs ? 'Guardado en Historial · session_14.m4a' : 'Saved in App History · session_14.m4a'}
                  </span>
                </div>
                <div className="audio-wave-bar" aria-hidden="true">
                  {activeMic.levels.map((lvl, i) => (
                    <span
                      key={i}
                      className="wave-bar"
                      style={{ height: `${lvl}%` }}
                    />
                  ))}
                </div>
              </div>
            </div>

            <div className="audio-highlights">
              <span>{isEs ? '✓ Detección automática de micrófonos' : '✓ Hot-plug microphone detection'}</span>
              <span>{isEs ? '✓ Vúmetro en vivo en pantalla' : '✓ Live on-screen VU level meter'}</span>
              <span>{isEs ? '✓ Guardado y listo para compartir (.m4a)' : '✓ Saved in History & ready to share (.m4a)'}</span>
            </div>
          </div>
        </div>
      </div>
      {/* Real Hardware Screenshots Strip (Current Wear OS & Android Captures) */}
      <div className="section-container">
        <div className="section-header">
          <span className="eyebrow">
            {isEs ? 'INTERFAZ REAL · ANDROID & WEAR OS' : 'REAL INTERFACE · ANDROID & WEAR OS'}
          </span>
          <h2>
            {isEs
              ? 'Capturas reales de Android y Wear OS.'
              : 'Real captures straight from Android & Wear OS.'}
          </h2>
          <p>
            {isEs
              ? 'Sin maquetas ficticias. Capturas reales tomadas directamente del teléfono Android y del smartwatch Wear OS.'
              : 'No mockups. Real captures taken directly from the Android phone and Wear OS smartwatch apps.'}
          </p>
        </div>

        <div className="screenshots-grid screenshots-grid--three">
          <figure className="shot-frame">
            <img
              src="./screenshots/wear-video.png"
              alt="InstaRemote Wear OS Video mode with red REC button and perimeter mode ring"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Wear OS · Modo Vídeo (REC)' : 'Wear OS · Video Mode (REC)'}</figcaption>
          </figure>
          <figure className="shot-frame">
            <img
              src="./screenshots/wear-main.png"
              alt="InstaRemote Wear OS Photo HDR mode controlled by rotating bezel"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Wear OS · Foto HDR (Bisel / Táctil)' : 'Wear OS · Photo HDR (Bezel / Touch)'}</figcaption>
          </figure>
          <figure className="shot-frame">
            <img
              src="./screenshots/wear-telemetry.png"
              alt="InstaRemote Wear OS live camera telemetry screen"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Wear OS · Telemetría en vivo' : 'Wear OS · Live Telemetry'}</figcaption>
          </figure>
          <figure className="shot-frame shot-frame--phone">
            <img
              src="./screenshots/mobile-camera.png"
              alt="InstaRemote Android Camera screen with Wake-on-BLE and live microphone VU meter"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Android · Cámara y vúmetro' : 'Android · Camera & Mic Meter'}</figcaption>
          </figure>
          <figure className="shot-frame shot-frame--phone">
            <img
              src="./screenshots/mobile-activity.png"
              alt="InstaRemote Android GNSS Activity screen with speed, distance, duration and altitude"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Android · Actividad GNSS' : 'Android · GNSS Activity'}</figcaption>
          </figure>
          <figure className="shot-frame shot-frame--phone">
            <img
              src="./screenshots/mobile-devices.png"
              alt="InstaRemote Android Devices, Direct BLE and Synced Audio settings screen"
              loading="lazy"
            />
            <figcaption>{isEs ? 'Android · Equipos y Audio' : 'Android · Devices & Audio'}</figcaption>
          </figure>
        </div>
      </div>

      {/* Verified Compatibility Summary */}
      <div className="section-container" id="compatibility">
        <div className="section-header">
          <span className="eyebrow">
            {isEs ? 'COMPATIBILIDAD TRANSPARENTE' : 'TRANSPARENT COMPATIBILITY'}
          </span>
          <h2>
            {isEs
              ? 'Construido con precisión de protocolo.'
              : 'Built with protocol-level precision.'}
          </h2>
        </div>

        <div className="compat-table-wrap">
          <table className="compat-table">
            <thead>
              <tr>
                <th>{isEs ? 'Capacidad' : 'Capability'}</th>
                <th>{isEs ? 'BLE Directo (BE80)' : 'Direct BLE (BE80)'}</th>
                <th>{isEs ? 'Mando GPS (CE80)' : 'GPS Remote (CE80)'}</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{isEs ? 'Iniciar / detener grabación' : 'Start / stop recording'}</td>
                <td>{isEs ? 'Verificado en ONE RS / X5 (en validación X3)' : 'Verified on ONE RS / X5 (X3 validation pending)'}</td>
                <td>{isEs ? 'Verificado en X3 (toggle disparador)' : 'Verified on X3 (shutter toggle)'}</td>
              </tr>
              <tr>
                <td>{isEs ? 'Encender cámara (Wake-on-BLE)' : 'Power on (Wake-on-BLE)'}</td>
                <td>{isEs ? 'Verificado en X3 (baliza ORBIT)' : 'Verified on X3 (ORBIT beacon)'}</td>
                <td>{isEs ? 'Verificado en X3' : 'Verified on X3'}</td>
              </tr>
              <tr>
                <td>{isEs ? 'Resolución y FPS' : 'Resolution & FPS'}</td>
                <td>{isEs ? 'Verificado en X3 (lectura/escritura)' : 'Verified on X3 (readback)'}</td>
                <td>{isEs ? 'No soportado' : 'Not supported'}</td>
              </tr>
              <tr>
                <td>{isEs ? 'Transmisión GPS + Exportación GPX/CSV' : 'Live GPS Streaming + GPX/CSV Export'}</td>
                <td>{isEs ? 'UPLOAD_GPS (GNSS 1–5 Hz + GPX/CSV)' : 'UPLOAD_GPS (1–5 Hz GNSS + GPX/CSV)'}</td>
                <td>{isEs ? 'NMEA 0x83 (1–5 Hz + GPX/CSV)' : 'NMEA 0x83 (1–5 Hz + GPX/CSV)'}</td>
              </tr>
              <tr>
                <td>{isEs ? 'Audio sincronizado (Micrófono móvil / USB-C / BT)' : 'Synced Audio (Phone / USB-C / BT Mic)'}</td>
                <td colSpan={2}>
                  {isEs
                    ? 'Grabación AAC 48 kHz (.m4a) en la app sincronizada con el inicio/parada de la cámara + vúmetro en vivo'
                    : 'In-app AAC 48 kHz (.m4a) recording auto-synced to camera start/stop + live VU meter'}
                </td>
              </tr>
              <tr>
                <td>{isEs ? 'Requisitos de dispositivo' : 'Device Requirements'}</td>
                <td colSpan={2}>
                  {isEs
                    ? 'Android 11+ (minSdk 30) · Cualquier smartwatch Wear OS 3+ (control táctil en pantalla; bisel giratorio y corona opcionales)'
                    : 'Android 11+ (minSdk 30) · Any Wear OS 3+ smartwatch (full touch controls; rotating bezel & crown optional)'}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      {/* Compact FAQ */}
      <div className="section-container" id="faq">
        <div className="section-header">
          <span className="eyebrow">FAQ</span>
          <h2>{isEs ? 'Preguntas frecuentes' : 'Frequently asked questions'}</h2>
        </div>

        <div className="faq-list">
          {FAQ_ITEMS.map((item, idx) => {
            const isOpen = openFaq === idx;
            return (
              <div key={idx} className={`faq-item ${isOpen ? 'is-open' : ''}`}>
                <button
                  type="button"
                  className="faq-trigger"
                  aria-expanded={isOpen}
                  onClick={() => setOpenFaq(isOpen ? null : idx)}
                >
                  <span>{isEs ? item.q.es : item.q.en}</span>
                  <span className="faq-plus" aria-hidden="true">
                    {isOpen ? '−' : '+'}
                  </span>
                </button>
                {isOpen && (
                  <div className="faq-answer">
                    <p>{isEs ? item.a.es : item.a.en}</p>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>

      {/* Final Download / Get InstaRemote Section (at the very end, right before footer) */}
      <div className="section-container" id="download">
        <div className="download-banner">
          <span className="eyebrow">
            {isEs ? 'DESCARGAR · ANDROID & WEAR OS' : 'GET INSTAREMOTE · ANDROID & WEAR OS'}
          </span>
          <h2>
            {isEs
              ? 'Instala el APK y toma el control.'
              : 'Get the APK and take control.'}
          </h2>
          <p className="download-lead">
            {isEs
              ? 'InstaRemote es 100 % gratis y de código abierto. Descarga los APK para teléfono Android (11+) y reloj Wear OS (3+) desde GitHub Releases o compila el proyecto tú mismo.'
              : 'InstaRemote is 100% free and open-source. Download the APKs for Android phones (11+) and Wear OS watches (3+) from GitHub Releases or build from source.'}
          </p>

          <div className="download-steps">
            <div className="download-step-card">
              <span className="download-step-num">01</span>
              <strong>{isEs ? 'Teléfono Android (11+)' : 'Android Phone (11+)'}</strong>
              <p>
                {isEs
                  ? 'Descarga app-mobile.apk desde GitHub Releases e instálalo directamente en tu teléfono.'
                  : 'Download app-mobile.apk from GitHub Releases and install it directly on your phone.'}
              </p>
            </div>
            <div className="download-step-card">
              <span className="download-step-num">02</span>
              <strong>{isEs ? 'Reloj Wear OS (3+)' : 'Wear OS Watch (3+)'}</strong>
              <p>
                {isEs
                  ? 'Instala app-wear.apk en cualquier smartwatch Wear OS 3+ vía ADB o Wear Installer.'
                  : 'Install app-wear.apk on any Wear OS 3+ smartwatch via ADB or Wear Installer.'}
              </p>
            </div>
          </div>

          <div className="cta-row cta-row--center">
            <a
              href={LINKS.releases}
              target="_blank"
              rel="noreferrer"
              className="btn-primary"
            >
              {isEs ? 'Descargar APK en GitHub Releases' : 'Download APK on GitHub Releases'}
            </a>
            <a
              href={LINKS.repo}
              target="_blank"
              rel="noreferrer"
              className="btn-secondary"
            >
              {isEs ? 'Ver código fuente en GitHub' : 'View Source on GitHub'}
            </a>
          </div>
        </div>
      </div>

      {/* Footer + Privacy & Independent App Notice */}
      <footer className="site-footer" id="privacy">
        <div className="section-container footer-inner">
          <div className="footer-brand">
            <strong>InstaRemote</strong>
            <p>
              {isEs
                ? 'Privacidad: en la app, los datos GPS y el audio se procesan localmente en tu dispositivo y se transmiten solo por Bluetooth a tu cámara (sin rastreadores). Esta web utiliza Umami autoalojado y respetuoso con la privacidad (sin cookies).'
                : 'Privacy: inside the app, GPS coordinates and audio stay on your device and transmit locally over Bluetooth to your camera (zero trackers). This website uses self-hosted, privacy-friendly Umami analytics (cookieless).'}
            </p>
            <p className="disclaimer">
              {isEs
                ? 'InstaRemote es una aplicación independiente de código abierto y no está afiliada, respaldada ni asociada oficialmente con Insta360 ni con Samsung.'
                : 'InstaRemote is an independent open-source application and is not affiliated with, endorsed by, or officially connected to Insta360 or Samsung.'}
            </p>
            <p className="footer-credit">
              {isEs ? 'Creada con ' : 'Crafted with '}
              <span className="footer-heart" aria-label={isEs ? 'amor' : 'love'}>♥</span>
              {isEs ? ' por ' : ' by '}
              <a href="https://brunomoya.com" target="_blank" rel="noreferrer">
                Bruno Moya
              </a>
              {' · '}
              <a href="https://brunomoya.com" target="_blank" rel="noreferrer" className="footer-credit-url">
                brunomoya.com
              </a>
            </p>
            <div className="footer-support-row">
              <a
                href={LINKS.kofi}
                target="_blank"
                rel="noreferrer"
                className="kofi-pill-btn"
              >
                <span aria-hidden="true">☕</span>
                <span>{isEs ? 'Apoyar InstaRemote en Ko-fi' : 'Support InstaRemote on Ko-fi'}</span>
              </a>
            </div>
          </div>

          <nav className="footer-links" aria-label="Footer links">
            <a href={LINKS.releases} target="_blank" rel="noreferrer">
              {isEs ? 'Descargar para Android' : 'Download for Android'}
            </a>
            <a href={LINKS.repo} target="_blank" rel="noreferrer">
              GitHub
            </a>
            <a href={LINKS.wearGuide} target="_blank" rel="noreferrer">
              Wear OS
            </a>
            <a href={LINKS.compatibility} target="_blank" rel="noreferrer">
              {isEs ? 'Compatibilidad' : 'Compatibility'}
            </a>
            <a href={LINKS.documentation} target="_blank" rel="noreferrer">
              {isEs ? 'Documentación' : 'Documentation'}
            </a>
            <a href={LINKS.limitations} target="_blank" rel="noreferrer">
              {isEs ? 'Limitaciones' : 'Limitations'}
            </a>
          </nav>
        </div>
      </footer>
    </section>
  );
}
