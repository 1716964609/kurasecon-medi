"use client";

import { usePatientFiles } from "@/features/files/patient-files";
import { fileUrl } from "@/lib/api";
import { ChartImages } from "./chart-images";

/** 本文に入れた図と写真。番号から、患者のファイルを引く */
export function RecordImages({
  patientId,
  fileIds,
  onRemove,
}: {
  patientId: number;
  fileIds: number[];
  onRemove?: (id: number) => void;
}) {
  const { data } = usePatientFiles(patientId, { enabled: fileIds.length > 0 });
  const images = fileIds.flatMap((id) => {
    const file = data?.patientFiles.find((f) => f.id === id);
    return file
      ? { id: String(id), title: file.title, url: fileUrl(file.storageKey), note: file.memo ?? undefined }
      : [];
  });
  return <ChartImages images={images} onRemove={onRemove && ((id) => onRemove(Number(id)))} />;
}
