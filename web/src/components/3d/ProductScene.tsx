import { Suspense, useMemo, useRef } from 'react';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { ContactShadows, Environment, Lightformer } from '@react-three/drei';
import * as THREE from 'three';
import { SharedDeviceState } from '../../state/RecordingState';
import { Insta360Model } from './Insta360Model';
import { PhoneModel } from './PhoneModel';
import { GalaxyWatchModel } from './GalaxyWatchModel';
import { ConnectionArc } from './ConnectionVisualization';
import { AdventureMountId, AdventureMountModels } from './AdventureMountModels';

interface ProductSceneProps {
  deviceState: SharedDeviceState;
  isMobile: boolean;
  reducedMotion: boolean;
  activeAdventureMount: AdventureMountId;
}

interface Pose {
  pos: [number, number, number];
  rot: [number, number, number];
  scale: number;
}

interface SceneKeyframe {
  p: number;
  camPos: [number, number, number];
  camLook: [number, number, number];
  x3: Pose;
  phone: Pose;
  watch: Pose;
  keyLightX: number;
}

function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

function smoothstep(t: number): number {
  const c = Math.max(0, Math.min(1, t));
  return c * c * (3 - 2 * c);
}

function lerpVec3(a: [number, number, number], b: [number, number, number], t: number): [number, number, number] {
  return [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)];
}

function lerpPose(a: Pose, b: Pose, t: number): Pose {
  return {
    pos: lerpVec3(a.pos, b.pos, t),
    rot: lerpVec3(a.rot, b.rot, t),
    scale: lerp(a.scale, b.scale, t),
  };
}

/**
 * Continuous master timeline keyframes (0.00 -> 1.00) with desktop & vertical mobile framing.
 * Zero cuts — every scene glides smoothly into the next.
 */
function getKeyframes(isMobile: boolean): SceneKeyframe[] {
  const mx = isMobile ? 0.52 : 1.0;
  const camZBoost = isMobile ? 2.1 : 0;

  return [
    // 0.00 — Scene 01 start: X3 suspended in obsidian darkness, Phone blurred behind
    {
      p: 0.0,
      camPos: [0.2 * mx, 0.2, 5.2 + camZBoost],
      camLook: [0.35 * mx, 0.05, 0],
      x3: { pos: [0.9 * mx, 0.05, 0.2], rot: [0.08, -0.45, -0.05], scale: 1.08 },
      phone: { pos: [2.2 * mx, -0.15, -2.6], rot: [0.05, -0.62, 0.04], scale: 0.92 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: -4.2,
    },
    // 0.11 — Scene 01 end: Diagonal hero composition, Phone illuminates
    {
      p: 0.11,
      camPos: [0.0, 0.1, 5.4 + camZBoost],
      camLook: [0.6 * mx, 0.0, 0],
      x3: { pos: [1.65 * mx, 0.25, 0.3], rot: [0.04, -0.28, -0.08], scale: 1.02 },
      phone: { pos: [0.25 * mx, -0.08, -0.2], rot: [0.02, -0.16, 0.04], scale: 0.96 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: 3.6,
    },
    // 0.18 — Scene 02: Dolly-in to Phone BLE scan + X3 right beside it (clean right space for copy)
    {
      p: 0.18,
      camPos: [0.0, 0.05, 5.65 + camZBoost],
      camLook: [0.0, 0.0, 0],
      x3: { pos: [-0.08 * mx, 0.05, -0.05], rot: [0.03, -0.22, 0], scale: 0.92 },
      phone: { pos: [-1.62 * mx, 0.0, 0.25], rot: [0.0, 0.18, 0], scale: 0.96 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: -1.4,
    },
    // 0.31 — Scene 03: Phone faces front + X3 synced recording & photo flash (clean left space for copy)
    {
      p: 0.31,
      camPos: [0.0, 0.05, 5.65 + camZBoost],
      camLook: [0.0, 0.0, 0],
      x3: { pos: [1.95 * mx, 0.05, 0.1], rot: [0.02, -0.24, 0], scale: 0.96 },
      phone: { pos: [0.42 * mx, 0.0, 0.3], rot: [0.0, -0.06, 0], scale: 0.96 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: 2.0,
    },
    // 0.39 — Transition: Push directly into the Insta360 X3 fisheye lens!
    {
      p: 0.39,
      camPos: [1.55 * mx, 0.65, 1.35],
      camLook: [1.55 * mx, 0.62, 0.2],
      x3: { pos: [1.55 * mx, 0.05, 0.15], rot: [0.0, 0.0, 0], scale: 1.05 },
      phone: { pos: [-1.4 * mx, -0.6, -1.2], rot: [0.1, 0.35, 0], scale: 0.85 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: 0.0,
    },
    // 0.45 — Scene 04: Outdoor GPS Telemetry (Phone subtly framed right showing live GNSS stream)
    {
      p: 0.45,
      camPos: [0.0, 0.0, 5.2 + camZBoost],
      camLook: [0.0, 0.0, 0],
      x3: { pos: [3.6 * mx, 0.2, -1.5], rot: [0.06, -0.4, 0], scale: 0.72 },
      phone: { pos: [1.75 * mx, -0.05, 0.3], rot: [0.04, -0.26, -0.02], scale: 0.94 },
      watch: { pos: [-5.5, -3.2, -3.5], rot: [0.2, 0.8, 0], scale: 0.01 },
      keyLightX: 2.8,
    },
    // 0.55 — Scene 05 start: Return to dark studio, Galaxy Watch4 Classic emerges in profile
    {
      p: 0.55,
      camPos: [-0.3 * mx, 0.1, 4.4 + camZBoost],
      camLook: [-0.35 * mx, 0.0, 0],
      x3: { pos: [5.2, 1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.4 },
      phone: { pos: [5.2, -1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.4 },
      watch: { pos: [-0.65 * mx, 0.0, 0.25], rot: [0.14, 0.88, -0.08], scale: 1.15 },
      keyLightX: -3.2,
    },
    // 0.63 — Scene 05 end: Smooth orbit around Galaxy Watch4 Classic to crisp front view
    {
      p: 0.63,
      camPos: [-0.25 * mx, 0.05, 4.1 + camZBoost],
      camLook: [-0.35 * mx, 0.0, 0],
      x3: { pos: [5.2, 1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.4 },
      phone: { pos: [5.2, -1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.4 },
      watch: { pos: [-0.7 * mx, 0.0, 0.45], rot: [0.05, 0.16, 0.0], scale: 1.22 },
      keyLightX: 2.2,
    },
    // 0.72 — Scene 06: MACRO of Galaxy Watch4 Classic Rotating Bezel (full bezel framed right, zero overlap!)
    {
      p: 0.72,
      camPos: [0.0, 0.0, 4.15 + camZBoost * 0.8],
      camLook: [0.0, 0.0, 0.0],
      x3: { pos: [5.5, 1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.35 },
      phone: { pos: [5.5, -1.8, -3.5], rot: [0.2, -0.9, 0], scale: 0.35 },
      watch: { pos: [0.95 * mx, 0.02, 0.35], rot: [0.1, -0.22, 0.0], scale: 1.12 },
      keyLightX: -1.8,
    },
    // 0.83 — Scene 07: All 3 devices in elevated Topology Triad (clean lower band for headline & tabs)
    {
      p: 0.83,
      camPos: [0.0, 0.15, 6.75 + camZBoost],
      camLook: [0.0, -0.22, 0],
      x3: { pos: [0.0, 0.92, -0.25], rot: [0.04, 0.0, 0], scale: 0.84 },
      phone: { pos: [-2.15 * mx, 0.65, 0.2], rot: [0.04, 0.26, 0], scale: 0.82 },
      watch: { pos: [2.15 * mx, 0.72, 0.3], rot: [0.04, -0.28, 0], scale: 0.86 },
      keyLightX: 0.0,
    },
    // 0.92 — Scene 08: Adventure sequence (X3 mounted on physical 3D mount + Watch triggering remotely!)
    {
      p: 0.92,
      camPos: [0.0, 0.05, 6.25 + camZBoost],
      camLook: [0.0, -0.15, 0],
      x3: { pos: [1.65 * mx, 0.85, -0.15], rot: [0.05, -0.32, 0.02], scale: 0.82 },
      phone: { pos: [-5.4, -1.8, -4.0], rot: [0.1, 0.4, 0], scale: 0.01 },
      watch: { pos: [-0.25 * mx, -0.78, 0.85], rot: [0.1, 0.18, 0], scale: 0.72 },
      keyLightX: 2.5,
    },
    // 1.00 — Scene 09: Final Hero Product Shot Triad Reunion (elevated cleanly above CTAs)
    {
      p: 1.0,
      camPos: [0.0, 0.12, 6.55 + camZBoost],
      camLook: [0.0, -0.28, 0],
      x3: { pos: [0.0, 0.92, 0.1], rot: [0.04, -0.14, 0], scale: 0.88 },
      phone: { pos: [-1.85 * mx, 0.68, -0.1], rot: [0.04, 0.28, 0.02], scale: 0.82 },
      watch: { pos: [1.82 * mx, 0.72, 0.24], rot: [0.06, -0.3, -0.02], scale: 0.88 },
      keyLightX: 1.6,
    },
  ];
}

function RiggedHardwareStage({
  deviceState,
  isMobile,
  reducedMotion,
  activeAdventureMount,
}: ProductSceneProps) {
  const { camera } = useThree();
  const x3Ref = useRef<THREE.Group>(null);
  const phoneRef = useRef<THREE.Group>(null);
  const watchRef = useRef<THREE.Group>(null);
  const keyLightRef = useRef<THREE.SpotLight>(null);

  const keyframes = useMemo(() => getKeyframes(isMobile), [isMobile]);
  const lookTarget = useMemo(() => new THREE.Vector3(), []);

  useFrame(({ clock }, delta) => {
    const p = deviceState.scrollProgress;
    // Locate surrounding keyframes
    let k0 = keyframes[0];
    let k1 = keyframes[keyframes.length - 1];
    for (let i = 0; i < keyframes.length - 1; i++) {
      if (p >= keyframes[i].p && p <= keyframes[i + 1].p) {
        k0 = keyframes[i];
        k1 = keyframes[i + 1];
        break;
      }
    }

    const span = Math.max(0.0001, k1.p - k0.p);
    const t = smoothstep((p - k0.p) / span);

    const camPos = lerpVec3(k0.camPos, k1.camPos, t);
    const camLook = lerpVec3(k0.camLook, k1.camLook, t);
    const x3Pose = lerpPose(k0.x3, k1.x3, t);
    const phonePose = lerpPose(k0.phone, k1.phone, t);
    const watchPose = lerpPose(k0.watch, k1.watch, t);
    let lightX = lerp(k0.keyLightX, k1.keyLightX, t);

    // Subtle living studio breathing motion (disabled under prefers-reduced-motion)
    const elapsed = clock.getElapsedTime();
    const breath = reducedMotion ? 0 : Math.sin(elapsed * 0.9) * 0.035;
    const microYaw = reducedMotion ? 0 : Math.sin(elapsed * 0.55) * 0.04;

    // Scene 01 sweeping studio light beam on idle
    if (p < 0.05 && !reducedMotion) {
      lightX = Math.sin(elapsed * 0.65) * 4.4;
    }

    // Scene 07 Watch Direct topology: smoothly retract the Phone away so Watch + X3 own the stage!
    let phoneScaleMult = 1;
    let phoneZOffset = 0;
    if (deviceState.sceneIndex === 6 && deviceState.topology === 'watch-direct') {
      phoneScaleMult = 0.01;
      phoneZOffset = -4.5;
    }
    // Scene 07 Phone Direct: subtly dim/recede Watch
    let watchScaleMult = 1;
    let watchZOffset = 0;
    if (deviceState.sceneIndex === 6 && deviceState.topology === 'phone-direct') {
      watchScaleMult = 0.62;
      watchZOffset = -1.8;
    }

    const damp = Math.min(1, delta * 9);

    camera.position.lerp(new THREE.Vector3(camPos[0], camPos[1], camPos[2]), damp);
    lookTarget.lerp(new THREE.Vector3(camLook[0], camLook[1], camLook[2]), damp);
    camera.lookAt(lookTarget);

    if (x3Ref.current) {
      x3Ref.current.position.lerp(new THREE.Vector3(x3Pose.pos[0], x3Pose.pos[1] + breath, x3Pose.pos[2]), damp);
      x3Ref.current.rotation.x = THREE.MathUtils.lerp(x3Ref.current.rotation.x, x3Pose.rot[0], damp);
      x3Ref.current.rotation.y = THREE.MathUtils.lerp(x3Ref.current.rotation.y, x3Pose.rot[1] + microYaw, damp);
      x3Ref.current.rotation.z = THREE.MathUtils.lerp(x3Ref.current.rotation.z, x3Pose.rot[2], damp);
      const s = THREE.MathUtils.lerp(x3Ref.current.scale.x, x3Pose.scale, damp);
      x3Ref.current.scale.setScalar(s);
    }

    if (phoneRef.current) {
      phoneRef.current.position.lerp(
        new THREE.Vector3(phonePose.pos[0], phonePose.pos[1] - breath * 0.7, phonePose.pos[2] + phoneZOffset),
        damp
      );
      phoneRef.current.rotation.x = THREE.MathUtils.lerp(phoneRef.current.rotation.x, phonePose.rot[0], damp);
      phoneRef.current.rotation.y = THREE.MathUtils.lerp(phoneRef.current.rotation.y, phonePose.rot[1] - microYaw * 0.6, damp);
      phoneRef.current.rotation.z = THREE.MathUtils.lerp(phoneRef.current.rotation.z, phonePose.rot[2], damp);
      const s = THREE.MathUtils.lerp(phoneRef.current.scale.x, phonePose.scale * phoneScaleMult, damp);
      phoneRef.current.scale.setScalar(s);
    }

    if (watchRef.current) {
      watchRef.current.position.lerp(
        new THREE.Vector3(watchPose.pos[0], watchPose.pos[1] + breath * 0.8, watchPose.pos[2] + watchZOffset),
        damp
      );
      watchRef.current.rotation.x = THREE.MathUtils.lerp(watchRef.current.rotation.x, watchPose.rot[0], damp);
      watchRef.current.rotation.y = THREE.MathUtils.lerp(watchRef.current.rotation.y, watchPose.rot[1] + microYaw * 0.5, damp);
      watchRef.current.rotation.z = THREE.MathUtils.lerp(watchRef.current.rotation.z, watchPose.rot[2], damp);
      const s = THREE.MathUtils.lerp(watchRef.current.scale.x, watchPose.scale * watchScaleMult, damp);
      watchRef.current.scale.setScalar(s);
    }

    if (keyLightRef.current) {
      keyLightRef.current.position.x = THREE.MathUtils.lerp(keyLightRef.current.position.x, lightX, damp);
    }
  });

  // Determine connection arcs visibility for Scene 02 (Connect), Scene 07 (Topologies), and Scene 08 (Adventure Mounts)
  const mx = isMobile ? 0.52 : 1.0;
  const showScene2Link = deviceState.sceneIndex === 1 && (deviceState.connectionStage === 'connecting' || deviceState.connectionStage === 'connected');
  const showScene7Links = deviceState.sceneIndex === 6;
  const showScene8Mount = deviceState.sceneIndex === 7;
  const useTransparentBg = deviceState.sceneIndex === 3 || deviceState.sceneIndex === 7;

  return (
    <>
      {!useTransparentBg && <color attach="background" args={['#08090B']} />}
      {!useTransparentBg && <fog attach="fog" args={['#08090B', 9, 22]} />}

      {/* Studio Lighting Rig */}
      <ambientLight intensity={0.28} />
      <spotLight
        ref={keyLightRef}
        position={[-3.5, 4.2, 5.5]}
        angle={0.45}
        penumbra={0.85}
        intensity={48}
        color="#F8FAFC"
        castShadow
      />
      {/* Cool titanium rim light */}
      <pointLight position={[4.2, 2.2, -3.5]} intensity={24} color="#93C5FD" />
      {/* Subtle warm / red recording bounce light */}
      <pointLight
        position={[0, -2.6, 2.5]}
        intensity={deviceState.isRecording ? 14 : 6}
        color={deviceState.isRecording ? '#FF3B30' : '#FFD600'}
      />

      {/* Procedural Studio Reflection Environment (zero external HDR network dependency!) */}
      <Environment resolution={256}>
        <Lightformer
          form="rect"
          intensity={2.4}
          position={[0, 5, 2]}
          rotation={[Math.PI / 2, 0, 0]}
          scale={[8, 2.5, 1]}
          color="#FFFFFF"
        />
        <Lightformer
          form="rect"
          intensity={1.6}
          position={[-5, 1, 3]}
          rotation={[0, Math.PI / 2.5, 0]}
          scale={[4, 6, 1]}
          color="#CBD5E1"
        />
        <Lightformer
          form="rect"
          intensity={1.4}
          position={[5, 0.5, -2]}
          rotation={[0, -Math.PI / 2, 0]}
          scale={[5, 4, 1]}
          color="#60A5FA"
        />
      </Environment>

      {/* The 3 Hero Hardware Devices */}
      <Insta360Model ref={x3Ref} deviceState={deviceState} />
      <PhoneModel ref={phoneRef} deviceState={deviceState} />
      <GalaxyWatchModel ref={watchRef} deviceState={deviceState} />

      {/* Scene 08: Physical 3D Adventure Mounts beneath the Insta360 X3 */}
      <AdventureMountModels
        activeMount={activeAdventureMount}
        visible={showScene8Mount}
        position={[1.65 * mx, 0.85, -0.15]}
        rotation={[0.05, -0.32, 0.02]}
        scale={0.82}
      />

      {/* Scene 08: Watch -> Mounted X3 remote trigger signal arc */}
      <ConnectionArc
        from={[-0.1 * mx, -0.45, 0.85]}
        to={[1.5 * mx, 0.72, -0.1]}
        color="#FFD600"
        opacity={showScene8Mount ? 0.92 : 0}
        arcHeight={0.55}
        pulseSpeed={1.15}
      />

      {/* Scene 02: Elegant BLE Signal Arc (Phone -> X3) */}
      <ConnectionArc
        from={[-1.45 * mx, 0.15, 0.25]}
        to={[-0.12 * mx, 0.18, -0.05]}
        color={deviceState.connectionStage === 'connected' ? '#34C759' : '#38BDF8'}
        opacity={showScene2Link ? 0.92 : 0}
        arcHeight={0.42}
        pulseSpeed={1.1}
      />

      {/* Scene 07: Topology Connection Arcs */}
      {/* Phone Direct & Companion: Phone <-> X3 */}
      <ConnectionArc
        from={[-2.0 * mx, 0.85, 0.2]}
        to={[-0.15, 1.0, -0.25]}
        color="#38BDF8"
        opacity={showScene7Links && deviceState.topology !== 'watch-direct' ? 0.95 : 0}
        arcHeight={0.55}
        pulseSpeed={0.95}
      />
      {/* Watch Direct: Watch <-> X3 */}
      <ConnectionArc
        from={[1.95 * mx, 0.85, 0.3]}
        to={[0.15, 1.0, -0.25]}
        color="#FFD600"
        opacity={showScene7Links && deviceState.topology === 'watch-direct' ? 0.98 : 0}
        arcHeight={0.55}
        pulseSpeed={1.05}
      />
      {/* Companion Mode: Watch -> Phone relay */}
      <ConnectionArc
        from={[1.85 * mx, 0.35, 0.3]}
        to={[-1.85 * mx, 0.35, 0.2]}
        color="#34C759"
        opacity={showScene7Links && deviceState.topology === 'companion' ? 0.9 : 0}
        arcHeight={-0.55}
        pulseSpeed={1.0}
      />

      {/* Soft Studio Contact Shadows */}
      <ContactShadows
        position={[0, -2.2, 0]}
        opacity={0.48}
        scale={12}
        blur={2.4}
        far={5}
        color="#000000"
      />
    </>
  );
}

export function ProductScene({
  deviceState,
  isMobile,
  reducedMotion,
  activeAdventureMount,
}: ProductSceneProps) {
  return (
    <div className="canvas-stage" aria-hidden="true">
      <Canvas
        shadows
        dpr={isMobile ? [1, 1.5] : [1, 2]}
        camera={{ fov: isMobile ? 46 : 38, near: 0.1, far: 40, position: [0, 0.2, 5.4] }}
        gl={{
          antialias: true,
          powerPreference: 'high-performance',
          alpha: true,
        }}
      >
        <Suspense fallback={null}>
          <RiggedHardwareStage
            deviceState={deviceState}
            isMobile={isMobile}
            reducedMotion={reducedMotion}
            activeAdventureMount={activeAdventureMount}
          />
        </Suspense>
      </Canvas>
    </div>
  );
}
