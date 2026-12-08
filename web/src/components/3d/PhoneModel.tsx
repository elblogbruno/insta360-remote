import { forwardRef } from 'react';
import * as THREE from 'three';
import { RoundedBox } from '@react-three/drei';
import { SharedDeviceState } from '../../state/RecordingState';
import { renderPhoneScreen } from '../../screens/renderPhoneScreen';
import { useDynamicScreenTexture } from './DeviceScreen';

interface PhoneModelProps {
  deviceState: SharedDeviceState;
  position?: [number, number, number];
  rotation?: [number, number, number];
  scale?: number;
  opacity?: number;
}

/**
 * High-detail PBR 3D model of a flagship Android smartphone (Samsung Galaxy S-series).
 * Features brushed titanium frame, floating triple rear lenses, physical buttons,
 * and an edge-to-edge dynamic OLED screen displaying the real InstaRemote Android UI.
 */
export const PhoneModel = forwardRef<THREE.Group, PhoneModelProps>(
  ({ deviceState, position = [0, 0, 0], rotation = [0, 0, 0], scale = 1 }, ref) => {
    const screenKey = [
      deviceState.phoneView,
      deviceState.connectionStage,
      deviceState.topology,
      deviceState.modeIndex,
      deviceState.isRecording ? 1 : 0,
      deviceState.recordingSeconds,
      deviceState.recButtonPressed ? 1 : 0,
      Math.round(deviceState.photoFlash * 10),
      deviceState.locale,
      Math.round(deviceState.telemetry.speedKmh),
      Math.round(deviceState.telemetry.distanceKm * 100),
      deviceState.telemetry.gpsQuality,
    ].join('|');

    const screenTexture = useDynamicScreenTexture(
      512,
      1080,
      renderPhoneScreen,
      deviceState,
      screenKey
    );

    return (
      <group ref={ref} name="AndroidPhone" position={position} rotation={rotation} scale={scale}>
        {/* Brushed Titanium Outer Frame */}
        <RoundedBox args={[1.44, 3.08, 0.165]} radius={0.14} smoothness={6} castShadow receiveShadow>
          <meshStandardMaterial color="#3A3E47" roughness={0.26} metalness={0.86} />
        </RoundedBox>

        {/* Matte Obsidian Back Glass */}
        <RoundedBox args={[1.38, 3.02, 0.02]} radius={0.11} smoothness={4} position={[0, 0, -0.078]}>
          <meshPhysicalMaterial
            color="#101217"
            roughness={0.34}
            metalness={0.18}
            clearcoat={0.45}
            clearcoatRoughness={0.25}
          />
        </RoundedBox>

        {/* Front Obsidian Glass Bezel */}
        <RoundedBox args={[1.38, 3.02, 0.016]} radius={0.11} smoothness={4} position={[0, 0, 0.078]}>
          <meshPhysicalMaterial
            color="#040507"
            roughness={0.05}
            metalness={0.1}
            clearcoat={1}
            clearcoatRoughness={0.04}
          />
        </RoundedBox>

        {/* Independent Edge-to-Edge Dynamic OLED Display */}
        <mesh name="PhoneDisplay" position={[0, 0, 0.088]}>
          <planeGeometry args={[1.31, 2.86]} />
          <meshBasicMaterial map={screenTexture} toneMapped={false} />
        </mesh>

        {/* Side Volume & Power Buttons (Right Edge) */}
        <RoundedBox args={[0.028, 0.36, 0.055]} radius={0.008} smoothness={2} position={[0.728, 0.56, 0]}>
          <meshStandardMaterial color="#585E6B" roughness={0.22} metalness={0.9} />
        </RoundedBox>
        <RoundedBox args={[0.028, 0.2, 0.055]} radius={0.008} smoothness={2} position={[0.728, 0.12, 0]}>
          <meshStandardMaterial color="#585E6B" roughness={0.22} metalness={0.9} />
        </RoundedBox>

        {/* Signature Floating Triple Rear Camera Rings */}
        {[1.06, 0.68, 0.30].map((yPos, idx) => (
          <group key={idx} position={[0.38, yPos, -0.095]} rotation={[0, Math.PI, 0]}>
            <mesh rotation={[Math.PI / 2, 0, 0]}>
              <cylinderGeometry args={[0.145, 0.15, 0.045, 36]} />
              <meshStandardMaterial color="#6D7380" roughness={0.22} metalness={0.92} />
            </mesh>
            <mesh position={[0, 0, 0.023]}>
              <circleGeometry args={[0.115, 32]} />
              <meshPhysicalMaterial
                color="#050811"
                roughness={0.04}
                metalness={0.2}
                clearcoat={1}
                iridescence={0.65}
              />
            </mesh>
          </group>
        ))}

        {/* Rear LED Flash */}
        <mesh position={[0.11, 0.87, -0.09]} rotation={[0, Math.PI, 0]}>
          <circleGeometry args={[0.042, 20]} />
          <meshStandardMaterial color="#E2D9C2" roughness={0.3} metalness={0.1} />
        </mesh>
      </group>
    );
  }
);

PhoneModel.displayName = 'PhoneModel';
