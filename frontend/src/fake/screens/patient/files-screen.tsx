"use client";

import { FileIcon, FilmIcon, ImageIcon, UploadIcon } from "lucide-react";
import Image from "next/image";
import { useRef, useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, type FormField } from "@/components/form-dialog";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { nextId, useFakeStore } from "@/fake/store";
import type { Patient, PatientFile } from "@/fake/types";
import { formatDateTime } from "@/lib/format";

/** 使える種類（BR-029） */
const ACCEPTED =
  /^(image\/|video\/|application\/pdf$)|(msword|ms-excel|officedocument\.(wordprocessingml|spreadsheetml))/;
const ACCEPT = "image/*,video/*,.pdf,.doc,.docx,.xls,.xlsx";

/** S12 ファイル（UC-015） */
export const FilesScreen = withPatient(function Files({ patient }: { patient: Patient }) {
  const { data, update } = useFakeStore();
  const input = useRef<HTMLInputElement>(null);
  const [folder, setFolder] = useState("すべて");
  const [uploading, setUploading] = useState<File | null>(null);
  const [rejected, setRejected] = useState<string | null>(null);
  const [opened, setOpened] = useState<PatientFile | null>(null);
  const [editing, setEditing] = useState<PatientFile | null>(null);
  const [deleting, setDeleting] = useState<PatientFile | null>(null);

  const fields: FormField[] = [
    { name: "title", label: "タイトル", required: true },
    { name: "folder", label: "フォルダ", type: "select", options: data.fileFolders, required: true },
    { name: "note", label: "備考" },
  ];

  const files = data.patientFiles
    .filter((f) => f.patientId === patient.id)
    .filter((f) => folder === "すべて" || f.folder === folder)
    .sort((a, b) => b.uploadedAt.localeCompare(a.uploadedAt));

  // 輸血の同意書は、フォルダで見分ける（UC-044）
  const isConsent = (file: PatientFile) =>
    data.consents.some((c) => c.fileId === file.id) ||
    (file.folder === "同意書" && data.orders.some((o) => o.kind === "輸血" && o.patientId === patient.id));

  function choose(file: File | undefined) {
    if (!file) return;
    const isAccepted = ACCEPTED.test(file.type);
    setRejected(isAccepted ? null : file.name);
    setUploading(isAccepted ? file : null);
  }

  return (
    <PatientLayout patient={patient} currentTab="ファイル">
      <div className="flex items-center">
        <Chips label="フォルダ" options={["すべて", ...data.fileFolders]} value={folder} onChange={setFolder} />
        <Button className="ml-auto font-bold" onClick={() => input.current?.click()}>
          <UploadIcon data-icon="inline-start" aria-hidden />
          ファイルを足す
        </Button>
        <input
          ref={input}
          type="file"
          hidden
          accept={ACCEPT}
          aria-label="ファイルを選ぶ"
          onChange={(event) => {
            choose(event.target.files?.[0]);
            event.target.value = "";
          }}
        />
      </div>
      {rejected && (
        <Notice tone="problem" title={`${rejected} は保存できません`}>
          使えるのは、画像、PDF、Word、Excel、動画です。
        </Notice>
      )}
      {files.length === 0 && (
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">ファイルはまだありません。</p>
      )}
      <ul className="grid grid-cols-3 gap-3 xl:grid-cols-4">
        {files.map((file) => (
          <li key={file.id}>
            <button
              type="button"
              className="flex w-full flex-col overflow-hidden rounded-lg bg-muted text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
              onClick={() => setOpened(file)}
            >
              <Thumbnail file={file} className="h-32" />
              <span className="flex flex-col gap-0.5 px-3.5 py-2.5">
                <span className="truncate font-bold">{file.title}</span>
                <span className="text-xs text-muted-foreground">
                  {file.folder}　{formatDateTime(file.uploadedAt)}
                </span>
              </span>
            </button>
          </li>
        ))}
      </ul>

      {uploading && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setUploading(null)}
          title="ファイルを足す"
          description={uploading.name}
          fields={fields}
          initial={{ title: uploading.name.replace(/\.[^.]+$/, ""), folder: folder === "すべて" ? "" : folder }}
          onSave={({ title, folder: to, note }) => {
            update((d) => ({
              patientFiles: [
                ...d.patientFiles,
                {
                  id: nextId(d.patientFiles),
                  patientId: patient.id,
                  folder: to,
                  title,
                  note,
                  fileName: uploading.name,
                  mimeType: uploading.type,
                  uploadedAt: d.now,
                  url: URL.createObjectURL(uploading),
                },
              ],
            }));
            setUploading(null);
          }}
        />
      )}
      <Dialog open={opened !== null} onOpenChange={(open) => !open && setOpened(null)}>
        {opened && (
          <DialogContent className="sm:max-w-3xl">
            <DialogHeader>
              <DialogTitle>{opened.title}</DialogTitle>
              <DialogDescription>
                {[opened.folder, opened.fileName, opened.note].filter(Boolean).join("　")}
              </DialogDescription>
            </DialogHeader>
            <Preview file={opened} />
            <DialogFooter>
              {/* 同意の記録に使っているものは、消すと同意の根拠がなくなる（BR-234） */}
              {isConsent(opened) && (
                <p className="mr-auto self-center text-xs text-muted-foreground">
                  同意書として使っているので、削除できません。
                </p>
              )}
              <Button
                variant="ghost"
                className="text-problem hover:text-problem"
                disabled={isConsent(opened)}
                onClick={() => {
                  setDeleting(opened);
                  setOpened(null);
                }}
              >
                削除
              </Button>
              <Button
                variant="secondary"
                onClick={() => {
                  setEditing(opened);
                  setOpened(null);
                }}
              >
                タイトルなどを直す
              </Button>
            </DialogFooter>
          </DialogContent>
        )}
      </Dialog>
      {editing && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setEditing(null)}
          title="ファイルを直す"
          description={editing.fileName}
          fields={fields}
          initial={{ title: editing.title, folder: editing.folder, note: editing.note ?? "" }}
          onSave={({ title, folder: to, note }) => {
            update((d) => ({
              patientFiles: d.patientFiles.map((f) => (f.id === editing.id ? { ...f, title, folder: to, note } : f)),
            }));
            setEditing(null);
          }}
        />
      )}
      <ConfirmDialog
        open={deleting !== null}
        onOpenChange={(open) => !open && setDeleting(null)}
        title={`「${deleting?.title}」を削除しますか`}
        description="元に戻せません。"
        action="削除する"
        onConfirm={() => update((d) => ({ patientFiles: d.patientFiles.filter((f) => f.id !== deleting?.id) }))}
      />
    </PatientLayout>
  );
});

function Thumbnail({ file, className }: { file: PatientFile; className: string }) {
  const Icon = file.mimeType.startsWith("image/")
    ? ImageIcon
    : file.mimeType.startsWith("video/")
      ? FilmIcon
      : FileIcon;
  return (
    <span className={`relative flex items-center justify-center bg-secondary ${className}`}>
      {file.url && file.mimeType.startsWith("image/") ? (
        <Image src={file.url} alt="" fill unoptimized className="object-cover" />
      ) : (
        <Icon className="size-9 text-muted-foreground" strokeWidth={1.4} aria-hidden />
      )}
    </span>
  );
}

function Preview({ file }: { file: PatientFile }) {
  if (!file.url)
    return (
      <p className="rounded-lg bg-muted px-4 py-16 text-center text-muted-foreground">見本なので、中身はありません。</p>
    );
  if (file.mimeType.startsWith("image/"))
    return (
      <span className="relative block h-120">
        <Image src={file.url} alt={file.title} fill unoptimized className="object-contain" />
      </span>
    );
  if (file.mimeType.startsWith("video/")) return <video src={file.url} controls className="max-h-120 w-full" />;
  if (file.mimeType === "application/pdf") return <iframe src={file.url} title={file.title} className="h-120 w-full" />;
  return (
    <a href={file.url} download={file.fileName} className="text-info underline">
      {file.fileName} を保存して開く
    </a>
  );
}
