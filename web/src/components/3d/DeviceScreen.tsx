import { useEffect, useMemo, useRef } from 'react';
import * as THREE from 'three';

/**
 * Reusable dynamic CanvasTexture hook for hardware screens.
 * Renders crisp 2D UI onto an offscreen canvas and marks the GPU texture dirty
 * only when the state key changes, preserving 60 FPS.
 */
export function useDynamicScreenTexture<T>(
  width: number,
  height: number,
  draw: (ctx: CanvasRenderingContext2D, w: number, h: number, state: T) => void,
  state: T,
  cacheKey: string
): THREE.CanvasTexture {
  const canvas = useMemo(() => {
    const c = document.createElement('canvas');
    c.width = width;
    c.height = height;
    return c;
  }, [width, height]);

  const texture = useMemo(() => {
    const tex = new THREE.CanvasTexture(canvas);
    tex.colorSpace = THREE.SRGBColorSpace;
    tex.anisotropy = 8;
    tex.minFilter = THREE.LinearMipmapLinearFilter;
    tex.magFilter = THREE.LinearFilter;
    tex.generateMipmaps = true;
    return tex;
  }, [canvas]);

  const lastKeyRef = useRef<string>('');

  useEffect(() => {
    if (lastKeyRef.current === cacheKey) return;
    lastKeyRef.current = cacheKey;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    draw(ctx, width, height, state);
    texture.needsUpdate = true;
  }, [canvas, texture, width, height, draw, state, cacheKey]);

  useEffect(() => {
    return () => {
      texture.dispose();
    };
  }, [texture]);

  return texture;
}
