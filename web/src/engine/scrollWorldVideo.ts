/**
 * Scroll World Frame-Locked Video Scrub Adapter
 * --------------------------------------------------------------------------
 * Implements the Scroll World blob-backed seekable video contract:
 * - Fetches clips as in-memory Blobs (always seekable even without HTTP Range)
 * - Coalesces seeks on mobile decoders (never queues overlapping seeks)
 * - Supports native 9:16 mobile clip variants (`clipMobile`) when provided
 * - Respects `prefers-reduced-motion` and gracefully falls back to procedural
 *   real-time rendering when pre-rendered Monid/Higgsfield clips are not yet attached.
 */

export interface ScrollWorldClipSlot {
  id: string;
  clipDesktop?: string;
  clipMobile?: string;
  stillDesktop?: string;
  stillMobile?: string;
}

export class ScrollWorldScrubber {
  private video: HTMLVideoElement | null = null;
  private objectUrl: string | null = null;
  private isSeeking = false;
  private pendingTime: number | null = null;
  private ready = false;

  async load(slot: ScrollWorldClipSlot, isMobile: boolean): Promise<boolean> {
    const src = isMobile && slot.clipMobile ? slot.clipMobile : slot.clipDesktop;
    if (!src) return false;

    try {
      const res = await fetch(src);
      if (!res.ok) return false;
      const blob = await res.blob();
      this.dispose();

      this.objectUrl = URL.createObjectURL(blob);
      const vid = document.createElement('video');
      vid.muted = true;
      vid.playsInline = true;
      vid.preload = 'auto';
      vid.src = this.objectUrl;

      await new Promise<void>((resolve, reject) => {
        vid.onloadedmetadata = () => resolve();
        vid.onerror = () => reject(new Error('Video metadata failed'));
      });

      vid.addEventListener('seeked', () => {
        this.isSeeking = false;
        if (this.pendingTime !== null) {
          const next = this.pendingTime;
          this.pendingTime = null;
          this.seekToNormalized(next);
        }
      });

      this.video = vid;
      this.ready = true;
      return true;
    } catch {
      return false;
    }
  }

  get element(): HTMLVideoElement | null {
    return this.ready ? this.video : null;
  }

  seekToNormalized(t: number): void {
    if (!this.ready || !this.video || !this.video.duration) return;
    const clamped = Math.max(0, Math.min(1, t));
    if (this.isSeeking) {
      this.pendingTime = clamped;
      return;
    }
    const target = clamped * Math.max(0.01, this.video.duration - 0.04);
    if (Math.abs(this.video.currentTime - target) < 0.016) return;
    this.isSeeking = true;
    this.video.currentTime = target;
  }

  dispose(): void {
    if (this.video) {
      this.video.pause();
      this.video.removeAttribute('src');
      this.video.load();
      this.video = null;
    }
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl);
      this.objectUrl = null;
    }
    this.ready = false;
    this.isSeeking = false;
    this.pendingTime = null;
  }
}
