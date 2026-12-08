import { useEffect, useRef, useState } from 'react';
import { Locale } from '../../config/content';

type WakeStage = 'off' | 'advertising' | 'booting' | 'awake';

interface WakeOnBleSectionProps {
  locale: Locale;
}

/**
 * Interactive Wake-on-BLE (ORBIT beacon) section.
 * Demonstrates waking a powered-off Insta360 X3 remotely over BLE without touching it.
 */
export function WakeOnBleSection({ locale }: WakeOnBleSectionProps) {
  const isEs = locale === 'es';
  const [stage, setStage] = useState<WakeStage>('off');
  const timersRef = useRef<number[]>([]);

  const clearTimers = () => {
    timersRef.current.forEach((id) => window.clearTimeout(id));
    timersRef.current = [];
  };

  useEffect(() => {
    return () => clearTimers();
  }, []);

  const triggerWakeSequence = () => {
    if (stage === 'advertising' || stage === 'booting') return;
    if (stage === 'awake') {
      clearTimers();
      setStage('off');
      return;
    }

    clearTimers();
    setStage('advertising');

    const t1 = window.setTimeout(() => setStage('booting'), 1150);
    const t2 = window.setTimeout(() => setStage('awake'), 2450);
    timersRef.current.push(t1, t2);
  };

  const statusText: Record<WakeStage, { en: string; es: string }> = {
    off: {
      en: 'Powered Off · Listening for BLE Wake Beacon',
      es: 'Apagada · Escuchando baliza Wake-on-BLE',
    },
    advertising: {
      en: 'Broadcasting ORBIT Wake-on-BLE Beacon...',
      es: 'Emitiendo baliza ORBIT Wake-on-BLE...',
    },
    booting: {
      en: 'Wake signal received · Booting Insta360 X3...',
      es: 'Señal recibida · Iniciando Insta360 X3...',
    },
    awake: {
      en: 'Insta360 X3 Awake · Connected & Ready',
      es: 'Insta360 X3 Encendida · Conectada y lista',
    },
  };

  return (
    <div className="section-container" id="wake-on-ble">
      <div className="section-header">
        <span className="eyebrow">
          {isEs ? 'WAKE-ON-BLE · VERIFICADO EN X3' : 'WAKE-ON-BLE · VERIFIED ON X3'}
        </span>
        <h2>
          {isEs
            ? 'Enciende tu cámara. Sin bajarla del soporte.'
            : 'Power it on. Without reaching for it.'}
        </h2>
        <p>
          {isEs
            ? 'Ahorra batería manteniendo tu Insta360 X3 apagada en el casco, el manillar o el palo selfie. Con un toque, InstaRemote emite la baliza BLE ORBIT para despertarla a distancia y dejarla lista para grabar.'
            : 'Save battery by keeping your Insta360 X3 powered off on your helmet, handlebar, or pole. With one tap, InstaRemote broadcasts the ORBIT BLE wake beacon to power it on remotely and reconnect.'}
        </p>
      </div>

      <div className="wake-stage-card">
        {/* Left Control Side: Phone / Watch Wake Trigger */}
        <div className="wake-controller">
          <span className="wake-device-label">
            {isEs ? 'MANDO INSTAREMOTE' : 'INSTAREMOTE TRIGGER'}
          </span>

          <button
            type="button"
            className={`wake-power-btn wake-power-btn--${stage}`}
            onClick={triggerWakeSequence}
          >
            <span className="wake-power-icon" aria-hidden="true">⏻</span>
            <span>
              {stage === 'off' && (isEs ? 'Encender (BLE)' : 'Wake Camera (BLE)')}
              {stage === 'advertising' && (isEs ? 'Emitiendo baliza...' : 'Sending beacon...')}
              {stage === 'booting' && (isEs ? 'Arrancando X3...' : 'Booting X3...')}
              {stage === 'awake' && (isEs ? 'Apagar demo' : 'Put back to sleep')}
            </span>
          </button>

          <div className="wake-steps-list">
            <div className={`wake-step-item ${stage !== 'off' ? 'is-done' : ''}`}>
              <span className="wake-step-num">01</span>
              <span>
                {isEs
                  ? 'Emite baliza Bluetooth LE ORBIT desde tu Android'
                  : 'Broadcasts ORBIT Bluetooth LE beacon from Android'}
              </span>
            </div>
            <div
              className={`wake-step-item ${stage === 'booting' || stage === 'awake' ? 'is-done' : ''}`}
            >
              <span className="wake-step-num">02</span>
              <span>
                {isEs
                  ? 'La Insta360 X3 sale del modo reposo y arranca'
                  : 'Insta360 X3 wakes from deep standby and boots'}
              </span>
            </div>
            <div className={`wake-step-item ${stage === 'awake' ? 'is-done' : ''}`}>
              <span className="wake-step-num">03</span>
              <span>
                {isEs
                  ? 'Reconexión automática lista para pulsar REC'
                  : 'Auto-reconnects ready for instant REC'}
              </span>
            </div>
          </div>

          <div className={`wake-status-pill wake-status-pill--${stage}`}>
            <span className="wake-status-dot" />
            <span>{isEs ? statusText[stage].es : statusText[stage].en}</span>
          </div>
        </div>

        {/* Center Animated BLE Beacon Wave */}
        <div className={`wake-signal-bridge wake-signal-bridge--${stage}`} aria-hidden="true">
          <div className="wake-wave-ring wake-wave-ring--1" />
          <div className="wake-wave-ring wake-wave-ring--2" />
          <div className="wake-wave-ring wake-wave-ring--3" />
          <span className="wake-beacon-code">BLE ORBIT</span>
        </div>

        {/* Right Hardware Visual: Animated Insta360 X3 Turning On */}
        <div className="wake-camera-wrap">
          <div className={`wake-x3-body wake-x3-body--${stage}`}>
            {/* Protruding 360 Fisheye Lens */}
            <div className="wake-x3-lens">
              <div className="wake-x3-lens-glass" />
            </div>

            {/* Status LED Bar */}
            <div className="wake-x3-led" />

            {/* 2.29" Front Touchscreen */}
            <div className="wake-x3-screen">
              {stage === 'off' && (
                <span className="wake-screen-off-label">
                  {isEs ? 'APAGADA' : 'POWER OFF'}
                </span>
              )}
              {stage === 'advertising' && (
                <span className="wake-screen-off-label wake-screen-pulse">
                  BLE WAKE...
                </span>
              )}
              {stage === 'booting' && (
                <div className="wake-screen-boot">
                  <strong>Insta360</strong>
                  <span>X3</span>
                </div>
              )}
              {stage === 'awake' && (
                <div className="wake-screen-ready">
                  <div className="wake-screen-top">
                    <span>BT · GPS</span>
                    <span className="wake-bat">84%</span>
                  </div>
                  <div className="wake-screen-center">360°</div>
                  <div className="wake-screen-bottom">
                    <strong>VIDEO</strong>
                    <span>5.7K 30fps</span>
                  </div>
                </div>
              )}
            </div>

            {/* Front Shutter & Lens Buttons */}
            <div className="wake-x3-buttons">
              <span className="wake-x3-btn wake-x3-btn--rec" />
              <span className="wake-x3-btn" />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
