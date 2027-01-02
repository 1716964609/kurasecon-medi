"use client";

import { useNow } from "@/lib/use-now";

export type PhoneScreenProps = { now: string; today: string };

/** 時刻は、画面を開いた端末で初めて決まる */
export const withNow = (Screen: React.ComponentType<PhoneScreenProps>) =>
  function PhoneScreen() {
    const now = useNow();
    return now && <Screen now={now} today={now.slice(0, 10)} />;
  };
