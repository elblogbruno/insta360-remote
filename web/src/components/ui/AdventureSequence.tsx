import { ADVENTURE_CONTEXTS, Locale } from '../../config/content';
import { AdventureMountId } from '../3d/AdventureMountModels';

interface AdventureSequenceProps {
  visible: boolean;
  opacity: number;
  activeMount: AdventureMountId;
  onSelectMount: (mount: AdventureMountId) => void;
  locale: Locale;
}

/**
 * Scene 08 — Connected Cinematic Adventure Sequence.
 * Smoothly cross-dissolves across 4 real out-of-reach camera mounts
 * (Helmet, Invisible Selfie Stick, Motorcycle, Trail Hiking) as the user scrolls
 * or clicks any mount step. Backdrop sits behind the 3D WebGL stage; HUD sits above.
 */
export function AdventureSequence({
  visible,
  opacity,
  activeMount,
  onSelectMount,
  locale,
}: AdventureSequenceProps) {
  if (!visible && opacity <= 0.01) return null;

  const isEs = locale === 'es';
  const current =
    ADVENTURE_CONTEXTS.find((item) => item.id === activeMount) ?? ADVENTURE_CONTEXTS[0];

  return (
    <>
      {/* Atmospheric backdrop BEHIND the 3D Canvas */}
      <div
        className={`adventure-atmosphere adventure-atmosphere--${current.id}`}
        style={{ opacity }}
        aria-hidden="true"
      />

      {/* Interactive HUD ABOVE the 3D Canvas */}
      <div className="adventure-hud-layer" style={{ opacity }} aria-hidden={!visible}>
        <div className="adventure-hud">
          <div className="adventure-rail" role="tablist" aria-label="Adventure camera mounts">
            {ADVENTURE_CONTEXTS.map((item, idx) => (
              <button
                key={item.id}
                type="button"
                role="tab"
                aria-selected={item.id === activeMount}
                className={`adventure-step ${item.id === activeMount ? 'is-active' : ''}`}
                onClick={() => onSelectMount(item.id as AdventureMountId)}
              >
                <span className="adventure-step-index">0{idx + 1}</span>
                <span className="adventure-step-label">
                  {isEs ? item.tag.es : item.tag.en}
                </span>
              </button>
            ))}
          </div>

          <div className="adventure-caption-box">
            <div className="adventure-meta-chips">
              <span className="meta-chip">{isEs ? current.mountPos.es : current.mountPos.en}</span>
              <span className="meta-chip">{current.speed}</span>
              <span className="meta-chip">{current.elevation}</span>
            </div>
            <h3 className="adventure-subhead">
              {isEs ? current.title.es : current.title.en}
            </h3>
            <p className="adventure-detail">
              {isEs ? current.detail.es : current.detail.en}
            </p>
          </div>
        </div>
      </div>
    </>
  );
}
