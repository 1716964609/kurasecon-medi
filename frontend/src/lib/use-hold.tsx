"use client";

import { useEffect, useState } from "react";
import { createPortal } from "react-dom";

type Held<Item> = { item: Item; x: number; y: number; over: string | null };

/** マウスは少し動かしたら、指とペンは少し押し続けたら持ち上がる。指で払ったときは、画面の送りのままにする */
const MOUSE_DISTANCE = 6;
const TOUCH_DELAY_MS = 300;
const TOUCH_SLIP = 10;

/**
 * 物をつかんで、別の場所に置く。置ける場所には data-drop を付け、その値を onDrop に渡す。
 * 置いただけでは何も変えず、呼んだ側で必ず確かめる窓を開く。つかめない人のために、同じことができるボタンも残す
 */
export function useHold<Item>({
  canDrop,
  onDrop,
}: {
  canDrop: (item: Item, target: string) => boolean;
  onDrop: (item: Item, target: string) => void;
}) {
  const [held, setHeld] = useState<Held<Item> | null>(null);
  const [pressed, setPressed] = useState<{ item: Item; x: number; y: number; isMouse: boolean } | null>(null);

  useEffect(() => {
    if (!pressed) return;
    let current: Held<Item> | null = null;
    const show = (next: Held<Item> | null) => {
      current = next;
      setHeld(next);
    };
    const lift = (x: number, y: number) => show({ item: pressed.item, x, y, over: null });
    const end = () => {
      show(null);
      setPressed(null);
    };
    const timer = pressed.isMouse ? undefined : setTimeout(() => lift(pressed.x, pressed.y), TOUCH_DELAY_MS);

    const move = (event: PointerEvent) => {
      const { clientX: x, clientY: y } = event;
      if (!current) {
        const distance = Math.hypot(x - pressed.x, y - pressed.y);
        if (pressed.isMouse && distance > MOUSE_DISTANCE) lift(x, y);
        else if (!pressed.isMouse && distance > TOUCH_SLIP) end();
        return;
      }
      const target = document.elementFromPoint(x, y)?.closest<HTMLElement>("[data-drop]")?.dataset.drop;
      show({ ...current, x, y, over: target !== undefined && canDrop(pressed.item, target) ? target : null });
    };
    const up = () => {
      const dropped = current;
      if (dropped) {
        // 置いたあとの「押した」は、選択として扱わない
        const swallow = (event: Event) => {
          event.stopPropagation();
          event.preventDefault();
        };
        window.addEventListener("click", swallow, { capture: true, once: true });
        setTimeout(() => window.removeEventListener("click", swallow, { capture: true }), 0);
      }
      end();
      if (dropped?.over) onDrop(dropped.item, dropped.over);
    };
    const escape = (event: KeyboardEvent) => event.key === "Escape" && end();
    // 持っている間は、指を動かしても画面を送らない
    const keepStill = (event: Event) => current && event.preventDefault();

    window.addEventListener("pointermove", move);
    window.addEventListener("pointerup", up);
    window.addEventListener("pointercancel", end);
    window.addEventListener("keydown", escape);
    window.addEventListener("touchmove", keepStill, { passive: false });
    window.addEventListener("contextmenu", keepStill);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", up);
      window.removeEventListener("pointercancel", end);
      window.removeEventListener("keydown", escape);
      window.removeEventListener("touchmove", keepStill);
      window.removeEventListener("contextmenu", keepStill);
    };
    // 押している間に canDrop と onDrop が変わっても、押し始めたときのものを使う
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pressed]);

  return {
    held,
    /** つかめるものに付ける */
    holdable: (item: Item) => ({
      onPointerDown: (event: React.PointerEvent) => {
        if (event.button !== 0) return;
        setPressed({ item, x: event.clientX, y: event.clientY, isMouse: event.pointerType === "mouse" });
      },
      onDragStart: (event: React.DragEvent) => event.preventDefault(),
    }),
  };
}

/** つかんでいるもの。指やマウスのすぐ上に浮かせる */
export function HeldItem({
  held,
  children,
}: {
  held: { x: number; y: number; over: string | null } | null;
  children: React.ReactNode;
}) {
  if (!held) return null;
  return createPortal(
    <div
      aria-hidden
      className="pointer-events-none fixed top-0 left-0 z-60 cursor-grabbing"
      style={{ transform: `translate(${held.x}px, ${held.y}px) translate(-50%, -70%) rotate(-2deg)` }}
    >
      {children}
    </div>,
    document.body,
  );
}
