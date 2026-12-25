import { useMemo } from "react";

interface QrMatrixSvgProps {
  value: string;
  size?: number;
  label?: string;
}

function hashSeed(input: string): number {
  let hash = 2166136261;
  for (let i = 0; i < input.length; i += 1) {
    hash ^= input.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return hash >>> 0;
}

function isFinderZone(row: number, col: number, modules: number): boolean {
  const topLeft = row < 7 && col < 7;
  const topRight = row < 7 && col >= modules - 7;
  const bottomLeft = row >= modules - 7 && col < 7;
  return topLeft || topRight || bottomLeft;
}

function finderBit(r: number, c: number): boolean {
  const border = r === 0 || r === 6 || c === 0 || c === 6;
  const core = r >= 2 && r <= 4 && c >= 2 && c <= 4;
  return border || core;
}

/**
 * Deterministic crisp SVG QR visual matrix derived from the live payment/check-in payload.
 */
export function QrMatrixSvg({
  value,
  size = 168,
  label = "Código QR de verificación ESPACIO",
}: QrMatrixSvgProps) {
  const modules = 25;

  const rects = useMemo(() => {
    let state = hashSeed(value);
    const nextBit = () => {
      state ^= state << 13;
      state ^= state >>> 17;
      state ^= state << 5;
      return (state >>> 0) % 100 < 48;
    };

    const items: Array<{ x: number; y: number }> = [];
    for (let row = 0; row < modules; row += 1) {
      for (let col = 0; col < modules; col += 1) {
        let on = false;
        if (row < 7 && col < 7) {
          on = finderBit(row, col);
        } else if (row < 7 && col >= modules - 7) {
          on = finderBit(row, col - (modules - 7));
        } else if (row >= modules - 7 && col < 7) {
          on = finderBit(row - (modules - 7), col);
        } else if (isFinderZone(row, col, modules)) {
          on = false;
        } else if (
          (row === 7 && col < 8) ||
          (col === 7 && row < 8) ||
          (row === 7 && col >= modules - 8) ||
          (col === modules - 8 && row < 8) ||
          (row === modules - 8 && col < 8) ||
          (col === 7 && row >= modules - 8)
        ) {
          on = false;
        } else if (row === 6 || col === 6) {
          on = (row + col) % 2 === 0;
        } else {
          on = nextBit();
        }
        if (on) {
          items.push({ x: col, y: row });
        }
      }
    }
    return items;
  }, [value]);

  const quiet = 2;
  const viewBoxSize = modules + quiet * 2;

  return (
    <svg
      role="img"
      aria-label={label}
      width={size}
      height={size}
      viewBox={`0 0 ${viewBoxSize} ${viewBoxSize}`}
      shapeRendering="crispEdges"
      style={{ display: "block", borderRadius: 8, background: "#FFFFFF" }}
    >
      <rect width={viewBoxSize} height={viewBoxSize} fill="#FFFFFF" />
      {rects.map(({ x, y }) => (
        <rect
          key={`${x}-${y}`}
          x={x + quiet}
          y={y + quiet}
          width={1}
          height={1}
          fill="#0F172A"
        />
      ))}
    </svg>
  );
}
