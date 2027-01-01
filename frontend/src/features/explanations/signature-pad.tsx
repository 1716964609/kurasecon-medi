"use client";

import { useRef } from "react";

export type Stroke = [number, number][];

const WIDTH = 900;
const HEIGHT = 260;

/** 指やペンで署名する欄。電子署名の法律にもとづくものではなく、書いた形を画像で残す（Q-430） */
export function SignaturePad({ strokes, onChange }: { strokes: Stroke[]; onChange: (strokes: Stroke[]) => void }) {
  const drawing = useRef<Stroke[] | null>(null);

  function pointOf(event: React.PointerEvent<SVGSVGElement>): [number, number] {
    const box = event.currentTarget.getBoundingClientRect();
    return [
      Math.round(((event.clientX - box.left) / box.width) * WIDTH),
      Math.round(((event.clientY - box.top) / box.height) * HEIGHT),
    ];
  }
  const change = (next: Stroke[]) => {
    drawing.current = next;
    onChange(next);
  };

  return (
    <svg
      viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
      role="img"
      aria-label="署名の欄"
      className="w-full max-w-4xl cursor-crosshair touch-none rounded-xl bg-white ring-2 ring-border"
      onPointerDown={(event) => {
        event.currentTarget.setPointerCapture(event.pointerId);
        change([...strokes, [pointOf(event)]]);
      }}
      onPointerMove={(event) => {
        const all = drawing.current;
        if (all) change([...all.slice(0, -1), [...all[all.length - 1], pointOf(event)]]);
      }}
      onPointerUp={() => (drawing.current = null)}
    >
      <line x1="40" y1="210" x2={WIDTH - 40} y2="210" stroke="#cfc3de" strokeWidth="2" />
      {strokes.map((points, index) => (
        <polyline
          key={index}
          points={[points[0], ...points].map((point) => point.join(",")).join(" ")}
          fill="none"
          stroke="#26222e"
          strokeWidth="5"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      ))}
    </svg>
  );
}

/** 署名を 1 枚の画像にする */
export async function signatureFile(strokes: Stroke[]): Promise<File> {
  const canvas = document.createElement("canvas");
  canvas.width = WIDTH;
  canvas.height = HEIGHT;
  const context = canvas.getContext("2d")!;
  context.fillStyle = "#ffffff";
  context.fillRect(0, 0, WIDTH, HEIGHT);
  context.strokeStyle = "#26222e";
  context.lineWidth = 5;
  context.lineCap = context.lineJoin = "round";
  for (const points of strokes) {
    context.beginPath();
    context.moveTo(...points[0]);
    for (const point of points) context.lineTo(...point);
    context.stroke();
  }
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/png"));
  return new File([blob!], "signature.png", { type: "image/png" });
}
