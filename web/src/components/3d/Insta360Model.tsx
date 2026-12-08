import { forwardRef, useMemo } from 'react';
import * as THREE from 'three';
import { RoundedBox } from '@react-three/drei';
import { SharedDeviceState } from '../../state/RecordingState';
import { renderCameraScreen } from '../../screens/renderCameraScreen';
import { useDynamicScreenTexture } from './DeviceScreen';

interface Insta360ModelProps {
  deviceState: SharedDeviceState;
  position?: [number, number, number];
  rotation?: [number, number, number];
  scale?: number;
}

/**
 * High-detail PBR 3D model of the Insta360 X3 (46 x 114 x 22.5 mm proportions).
 * Features dual protruding 360° fisheye coated glass lenses, live 2.29" curved
 * touchscreen with dynamic CanvasTexture, physical buttons, and status LED.
 */
export const Insta360Model = forwardRef<THREE.Group, Insta360ModelProps>(
  ({ deviceState, position = [0, 0, 0], rotation = [0, 0, 0], scale = 1 }, ref) => {
    const screenKey = [
      deviceState.modeIndex,
      deviceState.isRecording ? 1 : 0,
      deviceState.recordingSeconds,
      deviceState.connectionStage,
      deviceState.telemetry.gpsActive ? 1 : 0,
      deviceState.sceneIndex === 3 || deviceState.sceneIndex === 7 ? 'out' : 'in',
      Math.round(deviceState.photoFlash * 10),
    ].join('|');

    const screenTexture = useDynamicScreenTexture(
      512,
      768,
      renderCameraScreen,
      deviceState,
      screenKey
    );

    const ledColor = useMemo(() => {
      if (deviceState.isRecording) return '#FF3B30';
      if (deviceState.connectionStage === 'connected') return '#34C759';
      if (deviceState.connectionStage === 'connecting') return '#FFB300';
      return '#38BDF8';
    }, [deviceState.isRecording, deviceState.connectionStage]);

    const ledIntensity = deviceState.isRecording
      ? 2.8 + deviceState.signalPulse * 1.4
      : deviceState.connectionStage === 'connected'
        ? 1.6
        : 0.4;

    return (
      <group ref={ref} name="Insta360X3" position={position} rotation={rotation} scale={scale}>
        {/* Main Matte Graphite Chassis */}
        <RoundedBox args={[0.92, 2.28, 0.44]} radius={0.11} smoothness={6} castShadow receiveShadow>
          <meshStandardMaterial
            color="#17191E"
            roughness={0.58}
            metalness={0.22}
          />
        </RoundedBox>

        {/* Subtle Dark Metallic Mid-Frame Seam */}
        <RoundedBox args={[0.935, 2.24, 0.16]} radius={0.07} smoothness={4}>
          <meshStandardMaterial color="#23262E" roughness={0.36} metalness={0.65} />
        </RoundedBox>

        {/* Subtle Textured Grip Side Rails */}
        {[-0.462, 0.462].map((x, idx) => (
          <mesh key={idx} position={[x, -0.15, 0]}>
            <boxGeometry args={[0.014, 1.45, 0.24]} />
            <meshStandardMaterial color="#101216" roughness={0.85} metalness={0.08} />
          </mesh>
        ))}

        {/* FRONT 360° FISHEYE LENS ASSEMBLY (Top Front) */}
        <group name="FrontFisheyeLens" position={[0, 0.62, 0.22]}>
          {/* Outer machined gunmetal bezel */}
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.31, 0.33, 0.08, 48]} />
            <meshStandardMaterial color="#272B33" roughness={0.28} metalness={0.82} />
          </mesh>
          {/* Inner dark matte baffle ring */}
          <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, 0, 0.035]}>
            <cylinderGeometry args={[0.255, 0.275, 0.05, 48]} />
            <meshStandardMaterial color="#0A0B0E" roughness={0.7} metalness={0.2} />
          </mesh>
          {/* Deep optical sensor cavity */}
          <mesh position={[0, 0, 0.045]}>
            <circleGeometry args={[0.23, 40]} />
            <meshStandardMaterial color="#040508" roughness={0.15} metalness={0.9} />
          </mesh>
          {/* Protruding Fisheye Multi-Coated Optical Glass Dome */}
          <mesh position={[0, 0, 0.04]} scale={[1, 1, 0.68]}>
            <sphereGeometry args={[0.235, 40, 28, 0, Math.PI * 2, 0, Math.PI * 0.5]} />
            <meshPhysicalMaterial
              color="#0B1320"
              roughness={0.04}
              metalness={0.1}
              clearcoat={1}
              clearcoatRoughness={0.03}
              ior={1.54}
              reflectivity={1}
              iridescence={0.85}
              iridescenceIOR={1.38}
              iridescenceThicknessRange={[180, 420]}
            />
          </mesh>
        </group>

        {/* REAR 360° FISHEYE LENS ASSEMBLY (Top Back) */}
        <group name="RearFisheyeLens" position={[0, 0.62, -0.22]} rotation={[0, Math.PI, 0]}>
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.31, 0.33, 0.08, 48]} />
            <meshStandardMaterial color="#272B33" roughness={0.28} metalness={0.82} />
          </mesh>
          <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, 0, 0.035]}>
            <cylinderGeometry args={[0.255, 0.275, 0.05, 48]} />
            <meshStandardMaterial color="#0A0B0E" roughness={0.7} metalness={0.2} />
          </mesh>
          <mesh position={[0, 0, 0.04]} scale={[1, 1, 0.68]}>
            <sphereGeometry args={[0.235, 40, 28, 0, Math.PI * 2, 0, Math.PI * 0.5]} />
            <meshPhysicalMaterial
              color="#0B1320"
              roughness={0.04}
              metalness={0.1}
              clearcoat={1}
              clearcoatRoughness={0.03}
              ior={1.54}
              reflectivity={1}
              iridescence={0.85}
              iridescenceIOR={1.38}
              iridescenceThicknessRange={[180, 420]}
            />
          </mesh>
        </group>

        {/* Status Indicator LED (Front, just above touchscreen) */}
        <mesh position={[0, 0.22, 0.225]}>
          <capsuleGeometry args={[0.012, 0.08, 8, 12]} />
          <meshStandardMaterial
            color={ledColor}
            emissive={ledColor}
            emissiveIntensity={ledIntensity}
            toneMapped={false}
          />
        </mesh>

        {/* Front 2.29" Curved Touchscreen Bezel + Dynamic Display */}
        <group name="CameraDisplay" position={[0, -0.30, 0.222]}>
          {/* Glossy black glass frame */}
          <RoundedBox args={[0.74, 0.96, 0.018]} radius={0.04} smoothness={4}>
            <meshPhysicalMaterial
              color="#050608"
              roughness={0.08}
              metalness={0.15}
              clearcoat={1}
            />
          </RoundedBox>
          {/* Independent Dynamic Screen Mesh */}
          <mesh position={[0, 0, 0.011]}>
            <planeGeometry args={[0.66, 0.88]} />
            <meshBasicMaterial map={screenTexture} toneMapped={false} />
          </mesh>
        </group>

        {/* Front Physical Buttons below Touchscreen (Shutter + Lens Toggle) */}
        <group position={[0, -0.94, 0.224]}>
          {/* Shutter Button with subtle red ring */}
          <mesh position={[-0.18, 0, 0]} rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.095, 0.098, 0.024, 32]} />
            <meshStandardMaterial color="#1F222A" roughness={0.42} metalness={0.55} />
          </mesh>
          <mesh position={[-0.18, 0, 0.013]}>
            <ringGeometry args={[0.052, 0.068, 32]} />
            <meshBasicMaterial color="#FF3B30" />
          </mesh>
          {/* Mode / Lens Button */}
          <mesh position={[0.18, 0, 0]} rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.095, 0.098, 0.024, 32]} />
            <meshStandardMaterial color="#1F222A" roughness={0.42} metalness={0.55} />
          </mesh>
          <mesh position={[0.18, 0, 0.013]}>
            <ringGeometry args={[0.045, 0.056, 32]} />
            <meshBasicMaterial color="#B5BAC4" />
          </mesh>
        </group>

        {/* Right-Side Physical Power & Quick Buttons */}
        <RoundedBox args={[0.032, 0.24, 0.12]} radius={0.01} smoothness={3} position={[0.468, 0.12, 0]}>
          <meshStandardMaterial color="#272A32" roughness={0.35} metalness={0.75} />
        </RoundedBox>
        <RoundedBox args={[0.032, 0.16, 0.12]} radius={0.01} smoothness={3} position={[0.468, -0.18, 0]}>
          <meshStandardMaterial color="#272A32" roughness={0.35} metalness={0.75} />
        </RoundedBox>

        {/* Top Dual Microphone Grilles */}
        {[-0.16, 0.16].map((x, i) => (
          <mesh key={i} position={[x, 1.142, 0]}>
            <boxGeometry args={[0.1, 0.008, 0.05]} />
            <meshStandardMaterial color="#0A0B0D" roughness={0.9} />
          </mesh>
        ))}

        {/* Bottom 1/4" Tripod Thread Metallic Ring */}
        <mesh position={[0, -1.142, 0]} rotation={[Math.PI / 2, 0, 0]}>
          <ringGeometry args={[0.05, 0.11, 24]} />
          <meshStandardMaterial color="#8A909E" roughness={0.3} metalness={0.9} side={THREE.DoubleSide} />
        </mesh>
      </group>
    );
  }
);

Insta360Model.displayName = 'Insta360Model';
