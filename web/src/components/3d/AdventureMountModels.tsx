import { useRef } from 'react';
import { useFrame } from '@react-three/fiber';
import { RoundedBox } from '@react-three/drei';
import * as THREE from 'three';

export type AdventureMountId = 'helmet' | 'selfie' | 'moto' | 'hike';

interface AdventureMountModelsProps {
  activeMount: AdventureMountId;
  visible: boolean;
  position: [number, number, number];
  rotation?: [number, number, number];
  scale?: number;
}

/**
 * Four detailed PBR 3D physical mounts for Scene 08 ("Built for the adventure"),
 * positioned directly beneath the Insta360 X3 tripod thread so the camera is visibly
 * mounted out of reach while controlled remotely from the Galaxy Watch4 Classic.
 */
export function AdventureMountModels({
  activeMount,
  visible,
  position,
  rotation = [0, 0, 0],
  scale = 1,
}: AdventureMountModelsProps) {
  const groupRef = useRef<THREE.Group>(null);

  useFrame(({ clock }) => {
    if (!groupRef.current || !visible) return;
    const t = clock.getElapsedTime();
    // Subtle realistic micro-motion per mount (engine hum on moto, breeze on stick)
    if (activeMount === 'moto') {
      groupRef.current.position.y = position[1] + Math.sin(t * 28) * 0.008;
    } else {
      groupRef.current.position.y = position[1] + Math.sin(t * 1.1) * 0.03;
    }
  });

  if (!visible) return null;

  return (
    <group ref={groupRef} position={position} rotation={rotation} scale={scale}>
      {/* Shared GoPro/Insta360 2-prong CNC mount adapter + thumbscrew directly under X3 */}
      <group position={[0, -1.24, 0]}>
        <mesh>
          <cylinderGeometry args={[0.12, 0.14, 0.16, 24]} />
          <meshStandardMaterial color="#2A2E37" roughness={0.3} metalness={0.85} />
        </mesh>
        {/* Thumbscrew */}
        <mesh position={[0.22, -0.08, 0]} rotation={[0, 0, Math.PI / 2]}>
          <cylinderGeometry args={[0.075, 0.075, 0.24, 16]} />
          <meshStandardMaterial color="#181B21" roughness={0.45} metalness={0.6} />
        </mesh>
        <mesh position={[0.35, -0.08, 0]} rotation={[0, 0, Math.PI / 2]}>
          <cylinderGeometry args={[0.11, 0.11, 0.06, 8]} />
          <meshStandardMaterial color="#FFD600" roughness={0.35} metalness={0.5} />
        </mesh>
      </group>

      {/* 01. MTB HELMET MOUNT */}
      {activeMount === 'helmet' && (
        <group name="MountHelmet" position={[0, -2.35, -0.05]}>
          {/* Curved adhesive mount base */}
          <mesh position={[0, 0.96, 0]}>
            <cylinderGeometry args={[0.36, 0.44, 0.12, 32]} />
            <meshStandardMaterial color="#14161B" roughness={0.7} metalness={0.2} />
          </mesh>
          {/* Main MTB Enduro Helmet Shell */}
          <mesh scale={[1.15, 0.92, 1.32]} castShadow>
            <sphereGeometry args={[1.05, 40, 28, 0, Math.PI * 2, 0, Math.PI * 0.58]} />
            <meshStandardMaterial color="#1C2028" roughness={0.32} metalness={0.45} />
          </mesh>
          {/* Signal Yellow racing stripe along crest */}
          <mesh position={[0, 0.02, 0]} scale={[0.16, 0.935, 1.335]}>
            <sphereGeometry args={[1.05, 24, 24, 0, Math.PI * 2, 0, Math.PI * 0.56]} />
            <meshStandardMaterial color="#FFD600" roughness={0.28} metalness={0.3} />
          </mesh>
          {/* Sculpted Enduro Visor */}
          <RoundedBox
            args={[1.45, 0.10, 0.72]}
            radius={0.04}
            smoothness={4}
            position={[0, 0.34, 1.18]}
            rotation={[0.22, 0, 0]}
          >
            <meshStandardMaterial color="#121419" roughness={0.45} metalness={0.35} />
          </RoundedBox>
          {/* Inner EPS foam liner rim */}
          <mesh position={[0, -0.18, 0]} rotation={[Math.PI / 2, 0, 0]}>
            <torusGeometry args={[1.06, 0.08, 16, 48]} />
            <meshStandardMaterial color="#0D0E12" roughness={0.85} metalness={0.1} />
          </mesh>
        </group>
      )}

      {/* 02. 360° INVISIBLE CARBON SELFIE STICK */}
      {activeMount === 'selfie' && (
        <group name="MountSelfieStick" position={[0, -1.35, 0]} rotation={[0.12, 0, -0.16]}>
          {/* Top anodized locking collar */}
          <mesh position={[0, -0.05, 0]}>
            <cylinderGeometry args={[0.10, 0.10, 0.14, 28]} />
            <meshStandardMaterial color="#FFD600" roughness={0.25} metalness={0.85} />
          </mesh>
          {/* Upper slim telescopic carbon tube */}
          <mesh position={[0, -0.95, 0]}>
            <cylinderGeometry args={[0.068, 0.074, 1.75, 28]} />
            <meshStandardMaterial color="#181B22" roughness={0.26} metalness={0.72} />
          </mesh>
          {/* Mid telescopic locking ring */}
          <mesh position={[0, -1.82, 0]}>
            <cylinderGeometry args={[0.105, 0.105, 0.14, 28]} />
            <meshStandardMaterial color="#38BDF8" roughness={0.28} metalness={0.85} />
          </mesh>
          {/* Lower carbon shaft */}
          <mesh position={[0, -2.7, 0]}>
            <cylinderGeometry args={[0.095, 0.105, 1.7, 28]} />
            <meshStandardMaterial color="#14171D" roughness={0.34} metalness={0.62} />
          </mesh>
          {/* Rubberized knurled hand grip */}
          <mesh position={[0, -3.55, 0]}>
            <cylinderGeometry args={[0.135, 0.135, 0.95, 28]} />
            <meshStandardMaterial color="#0C0D10" roughness={0.9} metalness={0.05} />
          </mesh>
        </group>
      )}

      {/* 03. MOTORCYCLE CNC HANDLEBAR / TAIL MOUNT */}
      {activeMount === 'moto' && (
        <group name="MountMoto" position={[0, -1.45, 0]}>
          {/* Upper CNC ball joint */}
          <mesh position={[0, 0.02, 0]}>
            <sphereGeometry args={[0.15, 24, 24]} />
            <meshStandardMaterial color="#232730" roughness={0.4} metalness={0.7} />
          </mesh>
          {/* Articulated Double-Socket Aluminum Arm */}
          <RoundedBox args={[0.24, 0.95, 0.22]} radius={0.06} smoothness={3} position={[0, -0.45, 0]} rotation={[0, 0, 0.18]}>
            <meshStandardMaterial color="#3A3F4B" roughness={0.25} metalness={0.9} />
          </RoundedBox>
          {/* Red anodized tension knob on side of arm */}
          <mesh position={[0.24, -0.45, 0]} rotation={[0, 0, Math.PI / 2]}>
            <cylinderGeometry args={[0.14, 0.14, 0.18, 20]} />
            <meshStandardMaterial color="#FF3B30" roughness={0.28} metalness={0.78} />
          </mesh>
          {/* Lower CNC ball joint */}
          <mesh position={[-0.1, -0.96, 0]}>
            <sphereGeometry args={[0.15, 24, 24]} />
            <meshStandardMaterial color="#232730" roughness={0.4} metalness={0.7} />
          </mesh>
          {/* Heavy-duty Bar Clamp */}
          <mesh position={[-0.1, -1.26, 0]} rotation={[0, 0, Math.PI / 2]}>
            <cylinderGeometry args={[0.28, 0.28, 0.42, 32]} />
            <meshStandardMaterial color="#2A2E38" roughness={0.26} metalness={0.88} />
          </mesh>
          {/* Motorcycle Handlebar / Rear Rail Tube */}
          <mesh position={[-0.1, -1.26, 0]} rotation={[0.12, 0.25, Math.PI / 2]}>
            <cylinderGeometry args={[0.17, 0.17, 3.8, 32]} />
            <meshStandardMaterial color="#525866" roughness={0.2} metalness={0.94} />
          </mesh>
          {/* Textured Moto Grip on left end of bar */}
          <mesh position={[-1.45, -1.26, 0.34]} rotation={[0.12, 0.25, Math.PI / 2]}>
            <cylinderGeometry args={[0.21, 0.21, 1.05, 28]} />
            <meshStandardMaterial color="#111317" roughness={0.88} metalness={0.05} />
          </mesh>
        </group>
      )}

      {/* 04. ALPINE BACKPACK STRAP CLIP MOUNT */}
      {activeMount === 'hike' && (
        <group name="MountHike" position={[0, -1.55, -0.1]}>
          {/* Quick-release spring clip jaw */}
          <RoundedBox args={[0.56, 0.65, 0.34]} radius={0.06} smoothness={3} position={[0, 0.08, 0.05]}>
            <meshStandardMaterial color="#262A33" roughness={0.34} metalness={0.8} />
          </RoundedBox>
          {/* Green anodized lock tab */}
          <RoundedBox args={[0.42, 0.12, 0.38]} radius={0.03} smoothness={2} position={[0, 0.22, 0.06]}>
            <meshStandardMaterial color="#34C759" roughness={0.32} metalness={0.65} />
          </RoundedBox>
          {/* Padded Technical Backpack Shoulder Strap */}
          <RoundedBox
            args={[0.88, 3.2, 0.22]}
            radius={0.08}
            smoothness={4}
            position={[0, -0.45, -0.14]}
            rotation={[0.08, 0, -0.12]}
          >
            <meshStandardMaterial color="#191D24" roughness={0.86} metalness={0.08} />
          </RoundedBox>
          {/* Webbing daisy-chain loops along strap */}
          {[-0.9, -0.35, 0.2, 0.75].map((yPos, idx) => (
            <RoundedBox
              key={idx}
              args={[0.52, 0.12, 0.05]}
              radius={0.015}
              smoothness={2}
              position={[yPos * 0.12, yPos - 0.35, -0.02]}
              rotation={[0.08, 0, -0.12]}
            >
              <meshStandardMaterial color="#2B303A" roughness={0.75} metalness={0.15} />
            </RoundedBox>
          ))}
        </group>
      )}
    </group>
  );
}
