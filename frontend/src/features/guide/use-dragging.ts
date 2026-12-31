import { useEffect, useRef, useState } from "react";

type Position = { left: number; top: number };

/** 矢印キーで 1 回に動かす幅 */
const KEY_STEP = 24;
const ARROWS: Record<string, [x: number, y: number]> = {
  ArrowLeft: [-1, 0],
  ArrowRight: [1, 0],
  ArrowUp: [0, -1],
  ArrowDown: [0, 1],
};

/** 窓を、つかんで動かせるようにする。画面の外には出さない。動かすまでは position が null で、初めの場所に置く */
export function useDragging() {
  const windowRef = useRef<HTMLDivElement>(null);
  const grabbed = useRef<{ x: number; y: number } | null>(null);
  const [position, setPosition] = useState<Position | null>(null);

  function moveTo(left: number, top: number) {
    const box = windowRef.current?.getBoundingClientRect();
    if (!box) return;
    setPosition({
      left: Math.min(Math.max(0, left), Math.max(0, window.innerWidth - box.width)),
      top: Math.min(Math.max(0, top), Math.max(0, window.innerHeight - box.height)),
    });
  }

  // 画面を小さくしたときに、外に取り残されないようにする
  useEffect(() => {
    if (!position) return;
    const fit = () => moveTo(position.left, position.top);
    window.addEventListener("resize", fit);
    return () => window.removeEventListener("resize", fit);
  }, [position]);

  const handle = {
    onPointerDown(event: React.PointerEvent<HTMLElement>) {
      const box = windowRef.current?.getBoundingClientRect();
      if (!box || event.button !== 0) return;
      grabbed.current = { x: event.clientX - box.left, y: event.clientY - box.top };
      event.currentTarget.setPointerCapture(event.pointerId);
    },
    onPointerMove(event: React.PointerEvent<HTMLElement>) {
      if (grabbed.current) moveTo(event.clientX - grabbed.current.x, event.clientY - grabbed.current.y);
    },
    onPointerUp() {
      grabbed.current = null;
    },
    onPointerCancel() {
      grabbed.current = null;
    },
    onKeyDown(event: React.KeyboardEvent<HTMLElement>) {
      const arrow = ARROWS[event.key];
      const box = windowRef.current?.getBoundingClientRect();
      if (!arrow || !box) return;
      event.preventDefault();
      moveTo(box.left + arrow[0] * KEY_STEP, box.top + arrow[1] * KEY_STEP);
    },
  };

  return { windowRef, position, handle };
}
