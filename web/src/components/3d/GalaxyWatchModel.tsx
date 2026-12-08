import { forwardRef, useCallback, useMemo } from 'react';
import * as THREE from 'three';
import { RoundedBox } from '@react-three/drei';
import { SharedDeviceState } from '../../state/RecordingState';
import { renderWatchScreen } from '../../screens/renderWatchScreen';
import { useDynamicScreenTexture } from './DeviceScreen';

interface GalaxyWatchModelProps {
  deviceState: SharedDeviceState;
  position?: [number, number, number];
  rotation?: [number, number, number];
  scale?: number;
}

/**
 * High-detail PBR 3D model of the Samsung Galaxy Watch4 Classic (46mm proportions).
 * Structured with explicit sub-groups:
 *   - WatchBody (stainless steel chassis + 4 classic lugs + rear optical sensor)
 *   - RotatingBezel (physically animated knurled notched ring + minute rehaut)
 *   - Display (independent circular AMOLED CanvasTexture matching WearUi.kt)
 *   - DisplayGlass (reflective sapphire crystal cover)
 *   - SideButtons (two sculpted pushers at 2 & 4 o'clock, red home accent)
 *   - StrapTop / StrapBottom (curved matte black fluoroelastomer ridge straps)
 */
export const GalaxyWatchModel = forwardRef<THREE.Group, GalaxyWatchModelProps>(
  ({ deviceState, position = [0, 0, 0], rotation = [0, 0, 0], scale = 1 }, ref) => {
    const screenKey = [
      deviceState.modeIndex,
      deviceState.isRecording ? 1 : 0,
      deviceState.recordingSeconds,
      deviceState.connectionStage,
      deviceState.telemetry.gpsActive ? 1 : 0,
      deviceState.recButtonPressed ? 1 : 0,
      Math.round(deviceState.photoFlash * 10),
      deviceState.locale,
    ].join('|');

    const drawWatch = useCallback(
      (ctx: CanvasRenderingContext2D, w: number, _h: number, st: SharedDeviceState) => {
        renderWatchScreen(ctx, w, st);
      },
      []
    );

    const screenTexture = useDynamicScreenTexture(
      512,
      512,
      drawWatch,
      deviceState,
      screenKey
    );

    // 24 precision knurled teeth around the physical rotating bezel
    const bezelNotches = useMemo(() => {
      const items: Array<{ angle: number; x: number; y: number }> = [];
      const count = 24;
      const r = 0.895;
      for (let i = 0; i < count; i++) {
        const angle = (i / count) * Math.PI * 2;
        items.push({ angle, x: Math.cos(angle) * r, y: Math.sin(angle) * r });
      }
      return items;
    }, []);

    // 12 crisp inner rehaut tick markers
    const rehautTicks = useMemo(() => {
      const items: Array<{ angle: number; x: number; y: number; major: boolean }> = [];
      const count = 36;
      const r = 0.77;
      for (let i = 0; i < count; i++) {
        const angle = (i / count) * Math.PI * 2;
        items.push({ angle, x: Math.cos(angle) * r, y: Math.sin(angle) * r, major: i % 3 === 0 });
      }
      return items;
    }, []);

    return (
      <group ref={ref} name="GalaxyWatch4Classic" position={position} rotation={rotation} scale={scale}>
        {/* 1. WATCH BODY (Stainless Steel Case + 4 Classic Lugs + Rear Sensor) */}
        <group name="WatchBody">
          {/* Main brushed stainless steel cylindrical case */}
          <mesh rotation={[Math.PI / 2, 0, 0]} castShadow receiveShadow>
            <cylinderGeometry args={[0.92, 0.88, 0.28, 64]} />
            <meshStandardMaterial color="#343840" roughness={0.26} metalness={0.88} />
          </mesh>

          {/* Lower polished chamfer */}
          <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, 0, -0.14]}>
            <cylinderGeometry args={[0.88, 0.76, 0.06, 48]} />
            <meshStandardMaterial color="#1B1E24" roughness={0.35} metalness={0.78} />
          </mesh>

          {/* Rear BioActive Sensor Glass Dome */}
          <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, 0, -0.18]}>
            <cylinderGeometry args={[0.52, 0.44, 0.04, 40]} />
            <meshPhysicalMaterial color="#0A0C10" roughness={0.1} metalness={0.2} clearcoat={1} />
          </mesh>

          {/* 4 Classic Watch Lugs */}
          {[
            [-0.46, 0.96, 0.14],
            [0.46, 0.96, -0.14],
            [-0.46, -0.96, -0.14],
            [0.46, -0.96, 0.14],
          ].map(([lx, ly, rz], i) => (
            <RoundedBox
              key={i}
              args={[0.20, 0.46, 0.22]}
              radius={0.05}
              smoothness={3}
              position={[lx, ly, -0.02]}
              rotation={[ly > 0 ? 0.16 : -0.16, 0, rz]}
            >
              <meshStandardMaterial color="#383D46" roughness={0.25} metalness={0.9} />
            </RoundedBox>
          ))}
        </group>

        {/* 2. ROTATING BEZEL — Physically Animatable Group! */}
        <group name="RotatingBezel" position={[0, 0, 0.155]} rotation={[0, 0, -deviceState.bezelAngleRad]}>
          {/* Outer machined metallic bezel ring */}
          <mesh>
            <torusGeometry args={[0.825, 0.075, 24, 64]} />
            <meshStandardMaterial color="#252830" roughness={0.24} metalness={0.92} />
          </mesh>

          {/* Precision Knurled Grip Notches around the perimeter */}
          {bezelNotches.map((n, idx) => (
            <mesh
              key={idx}
              position={[n.x, n.y, 0.005]}
              rotation={[0, 0, n.angle]}
            >
              <boxGeometry args={[0.042, 0.056, 0.11]} />
              <meshStandardMaterial
                color={idx === 0 ? '#FFD600' : '#4A4F5A'}
                roughness={0.22}
                metalness={0.92}
              />
            </mesh>
          ))}

          {/* Inner sloped dark rehaut ring */}
          <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, 0, -0.015]}>
            <cylinderGeometry args={[0.79, 0.72, 0.07, 64, 1, true]} />
            <meshStandardMaterial
              color="#111318"
              roughness={0.4}
              metalness={0.6}
              side={THREE.DoubleSide}
            />
          </mesh>

          {/* Subtle engraved index markers on bezel face */}
          {rehautTicks.map((t, idx) => (
            <mesh key={idx} position={[t.x, t.y, 0.045]} rotation={[0, 0, t.angle]}>
              <boxGeometry args={[t.major ? 0.055 : 0.028, t.major ? 0.016 : 0.009, 0.004]} />
              <meshStandardMaterial
                color={idx === 9 ? '#FF3B30' : '#B5BAC4'}
                roughness={0.3}
                metalness={0.5}
              />
            </mesh>
          ))}
        </group>

        {/* 3. INDEPENDENT CIRCULAR AMOLED DISPLAY */}
        <mesh name="Display" position={[0, 0, 0.146]}>
          <circleGeometry args={[0.72, 64]} />
          <meshBasicMaterial map={screenTexture} toneMapped={false} />
        </mesh>

        {/* 4. SAPPHIRE CRYSTAL DISPLAY GLASS */}
        <mesh name="DisplayGlass" position={[0, 0, 0.156]}>
          <circleGeometry args={[0.725, 64]} />
          <meshPhysicalMaterial
            color="#FFFFFF"
            transparent
            opacity={0.07}
            roughness={0.04}
            metalness={0.05}
            clearcoat={1}
            clearcoatRoughness={0.02}
            reflectivity={0.95}
          />
        </mesh>

        {/* 5. SIDE BUTTONS (2 o'clock Home button w/ red accent + 4 o'clock Back button) */}
        <group name="SideButtons">
          {/* Top-right Home Pusher (2 o'clock) */}
          <group position={[0.84, 0.44, 0.01]} rotation={[0, 0, Math.PI / 6]}>
            <RoundedBox args={[0.12, 0.24, 0.11]} radius={0.025} smoothness={3}>
              <meshStandardMaterial color="#464C58" roughness={0.24} metalness={0.9} />
            </RoundedBox>
            {/* Signature Galaxy Watch4 Classic red accent line */}
            <mesh position={[0.058, 0, 0]}>
              <boxGeometry args={[0.008, 0.17, 0.05]} />
              <meshStandardMaterial color="#FF3B30" emissive="#FF3B30" emissiveIntensity={0.45} />
            </mesh>
          </group>

          {/* Bottom-right Back Pusher (4 o'clock) */}
          <group position={[0.84, -0.44, 0.01]} rotation={[0, 0, -Math.PI / 6]}>
            <RoundedBox args={[0.12, 0.24, 0.11]} radius={0.025} smoothness={3}>
              <meshStandardMaterial color="#464C58" roughness={0.24} metalness={0.9} />
            </RoundedBox>
          </group>
        </group>

        {/* 6. STRAP TOP (Curved Matte Black Fluoroelastomer Ridge Band) */}
        <group name="StrapTop">
          <RoundedBox
            args={[0.74, 0.95, 0.14]}
            radius={0.045}
            smoothness={4}
            position={[0, 1.32, -0.14]}
            rotation={[0.28, 0, 0]}
          >
            <meshStandardMaterial color="#13151A" roughness={0.84} metalness={0.06} />
          </RoundedBox>
          <RoundedBox
            args={[0.70, 0.85, 0.12]}
            radius={0.04}
            smoothness={3}
            position={[0, 2.08, -0.44]}
            rotation={[0.52, 0, 0]}
          >
            <meshStandardMaterial color="#111317" roughness={0.86} metalness={0.05} />
          </RoundedBox>
        </group>

        {/* 7. STRAP BOTTOM */}
        <group name="StrapBottom">
          <RoundedBox
            args={[0.74, 0.95, 0.14]}
            radius={0.045}
            smoothness={4}
            position={[0, -1.32, -0.14]}
            rotation={[-0.28, 0, 0]}
          >
            <meshStandardMaterial color="#13151A" roughness={0.84} metalness={0.06} />
          </RoundedBox>
          <RoundedBox
            args={[0.70, 0.85, 0.12]}
            radius={0.04}
            smoothness={3}
            position={[0, -2.08, -0.44]}
            rotation={[-0.52, 0, 0]}
          >
            <meshStandardMaterial color="#111317" roughness={0.86} metalness={0.05} />
          </RoundedBox>
        </group>
      </group>
    );
  }
);

GalaxyWatchModel.displayName = 'GalaxyWatchModel';
