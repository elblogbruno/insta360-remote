import { useMemo, useRef } from 'react';
import { useFrame } from '@react-three/fiber';
import * as THREE from 'three';

interface ConnectionArcProps {
  from: [number, number, number];
  to: [number, number, number];
  color: string;
  opacity: number;
  arcHeight?: number;
  pulseSpeed?: number;
}

/**
 * Refined optical signal arc connecting two devices (BLE / GNSS link).
 * Intentionally minimalist and physically grounded — no sci-fi lightning clutter.
 */
export function ConnectionArc({
  from,
  to,
  color,
  opacity,
  arcHeight = 0.55,
  pulseSpeed = 0.9,
}: ConnectionArcProps) {
  const bead1Ref = useRef<THREE.Mesh>(null);
  const bead2Ref = useRef<THREE.Mesh>(null);

  const { curve, lineObject } = useMemo(() => {
    const start = new THREE.Vector3(...from);
    const end = new THREE.Vector3(...to);
    const mid = start.clone().lerp(end, 0.5);
    mid.y += arcHeight;
    mid.z += 0.25;

    const c = new THREE.QuadraticBezierCurve3(start, mid, end);
    const pts = c.getPoints(48);
    const geom = new THREE.BufferGeometry().setFromPoints(pts);
    const mat = new THREE.LineBasicMaterial({
      color,
      transparent: true,
      opacity: opacity * 0.48,
    });
    const lineObj = new THREE.Line(geom, mat);
    return { curve: c, lineObject: lineObj };
  }, [from[0], from[1], from[2], to[0], to[1], to[2], arcHeight, color, opacity]);

  useFrame(({ clock }) => {
    if (opacity < 0.02) return;
    const t1 = (clock.getElapsedTime() * pulseSpeed) % 1;
    const t2 = (t1 + 0.5) % 1;
    if (bead1Ref.current) {
      curve.getPoint(t1, bead1Ref.current.position);
    }
    if (bead2Ref.current) {
      curve.getPoint(t2, bead2Ref.current.position);
    }
  });

  if (opacity < 0.02) return null;

  return (
    <group>
      <primitive object={lineObject} />
      <mesh ref={bead1Ref}>
        <sphereGeometry args={[0.042, 16, 16]} />
        <meshBasicMaterial color={color} transparent opacity={opacity} toneMapped={false} />
      </mesh>
      <mesh ref={bead2Ref}>
        <sphereGeometry args={[0.032, 16, 16]} />
        <meshBasicMaterial color="#FFFFFF" transparent opacity={opacity * 0.85} toneMapped={false} />
      </mesh>
    </group>
  );
}
