import { clamp, edgeLimit, zoomTranslation } from './zoom-math';

describe('zoom math', () => {
  it('clamps a value into its range', () => {
    expect(clamp(5, 1, 4)).toBe(4);
    expect(clamp(-2, 1, 4)).toBe(1);
    expect(clamp(2, 1, 4)).toBe(2);
  });

  it('allows no movement at fit size and half the extra size on each side when zoomed', () => {
    expect(edgeLimit(400, 1)).toBe(0);
    expect(edgeLimit(400, 2)).toBe(200);
    expect(edgeLimit(400, 3)).toBe(400);
  });

  it('keeps the point under the fingers in place while zooming', () => {
    // Zooming to 2x about a point 100 right of the center from a centered photo: the photo moves
    // left by 100 so that point stays under the fingers.
    expect(zoomTranslation(100, 0, 2, 400, 2)).toBe(-100);
    // Pinching about the center does not move the photo.
    expect(zoomTranslation(0, 0, 2, 400, 2)).toBe(0);
  });

  it('never moves the photo past its edges', () => {
    // A point at the far right edge at 2x would ask for -200; the limit at 2x is 200 so it fits,
    // but a point beyond the area (fingers drifting off) is held at the edge.
    expect(zoomTranslation(500, 0, 2, 400, 2)).toBe(-200);
    expect(zoomTranslation(-500, 0, 2, 400, 2)).toBe(200);
  });

  it('continues from where the photo already was', () => {
    // Already moved 50 to the left at 2x, then zoomed a further 1.5x about the center.
    expect(zoomTranslation(0, -50, 1.5, 400, 3)).toBe(-75);
  });
});
