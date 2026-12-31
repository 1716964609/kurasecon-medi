"use client";

import { useFakeStore } from "@/fake/store";
import { GuideButton } from "@/features/guide/guide-button";
import { roleOf } from "@/guide";

/** バックエンドにつながないときの「手引き」。職員を切り替えたら、その職種の手引きに替える */
export function SampleGuideButton() {
  const { data } = useFakeStore();
  const role = roleOf(data.staffMembers.find((staff) => staff.name === data.currentStaff)?.jobType);
  return <GuideButton key={role} role={role} />;
}
