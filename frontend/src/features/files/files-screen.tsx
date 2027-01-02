"use client";

import { FileIcon, FilmIcon, ImageIcon, UploadIcon } from "lucide-react";
import Image from "next/image";
import { useRef, useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { ImageViewer } from "@/components/image-viewer";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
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
import { graphql } from "@/gql";
import { fileUrl } from "@/lib/api";
import { formatDateTime, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { ALL } from "@/lib/use-url-filters";
import { usePatientFiles, useSavePatientFile, type PatientFile } from "./patient-files";

const FOLDERS = graphql(`
  query PatientFileFolders {
    patientFileFolders {
      id
      name
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdatePatientFile($id: Long!, $input: PatientFileInput!) {
    updatePatientFile(id: $id, input: $input) {
      id
    }
  }
`);

const DELETE = graphql(`
  mutation DeletePatientFile($id: Long!) {
    deletePatientFile(id: $id, acceptsWarnings: true)
  }
`);

/** 使える種類（BR-029）。バックエンドも同じ種類を確かめる */
const ACCEPTED =
  /^(image\/|video\/|application\/pdf$)|(msword|ms-excel|officedocument\.(wordprocessingml|spreadsheetml))/;
const ACCEPT = "image/*,video/*,.pdf,.doc,.docx,.xls,.xlsx";
const NO_FOLDER = "フォルダなし";

/** S12 ファイル（UC-015） */
export const FilesScreen = withPatient(function Files({ patient, now }) {
  const act = useAction();
  const saveFile = useSavePatientFile();
  const query = usePatientFiles(patient.id);
  const folders = useData(FOLDERS, {}).data?.patientFileFolders ?? [];
  const input = useRef<HTMLInputElement>(null);
  const [folder, setFolder] = useState(ALL);
  const [rejected, setRejected] = useState<string | null>(null);
  const [uploading, setUploading] = useState<File | null>(null);
  const [target, setTarget] = useState<{ type: "見る" | "直す" | "削除"; file: PatientFile } | null>(null);
  const close = () => setTarget(null);

  const nameOf = ({ patientFileFolderId: id }: PatientFile) => folders.find((f) => f.id === id)?.name ?? NO_FOLDER;
  const all = query.data?.patientFiles ?? [];
  const tabs = [
    ALL,
    ...folders.map(({ name }) => name),
    ...(all.some((f) => nameOf(f) === NO_FOLDER) ? [NO_FOLDER] : []),
  ];
  const files = all
    .filter((file) => folder === ALL || nameOf(file) === folder)
    .sort((a, b) => b.uploadedAt.localeCompare(a.uploadedAt));

  const fileOf = (id: string) => files.find((file) => String(file.id) === id)!;

  const fields: FormField[] = [
    { name: "title", label: "タイトル", required: true },
    {
      name: "folder",
      label: "フォルダ",
      type: "select",
      options: folders.map(({ id, name }) => ({ value: String(id), label: name })),
    },
    { name: "memo", label: "備考" },
  ];
  const toInput = ({ title, folder: folderId, memo }: FormValues) => ({
    title,
    patientFileFolderId: folderId ? Number(folderId) : null,
    memo: memo || null,
  });

  function choose(file: File | undefined) {
    if (!file) return;
    const isAccepted = ACCEPTED.test(file.type);
    setRejected(isAccepted ? null : file.name);
    setUploading(isAccepted ? file : null);
  }

  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="ファイル">
      <div className="flex items-start gap-3">
        <Chips label="フォルダ" options={tabs} value={folder} onChange={setFolder} />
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
      <Loaded query={query}>
        {() =>
          files.length === 0 ? (
            <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
              ファイルはまだありません。
            </p>
          ) : (
            <ul className="grid grid-cols-3 gap-3 xl:grid-cols-4">
              {files.map((file) => (
                <li key={file.id}>
                  <button
                    type="button"
                    className="flex w-full flex-col overflow-hidden rounded-lg bg-muted text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
                    onClick={() => setTarget({ type: "見る", file })}
                  >
                    <Thumbnail file={file} />
                    <span className="flex flex-col gap-0.5 px-3.5 py-2.5">
                      <span className="truncate font-bold">{file.title}</span>
                      <span className="text-xs text-muted-foreground">
                        {nameOf(file)}　{formatDateTime(toLocal(file.uploadedAt))}
                      </span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>

      {uploading && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setUploading(null)}
          title="ファイルを足す"
          description={uploading.name}
          fields={fields}
          initial={{
            title: uploading.name.replace(/\.[^.]+$/, ""),
            folder: String(folders.find(({ name }) => name === folder)?.id ?? ""),
          }}
          onSave={async (values) => {
            await saveFile(patient.id, uploading, toInput(values));
            setUploading(null);
          }}
        />
      )}
      {target?.type === "見る" && isImage(target.file) && (
        <ImageViewer
          images={files.filter(isImage).map(({ id, title, storageKey, memo }) => ({
            id: String(id),
            title,
            url: fileUrl(storageKey),
            note: memo ?? undefined,
          }))}
          startId={String(target.file.id)}
          onClose={close}
          actions={(id) => <FileActions onSelect={(type) => setTarget({ type, file: fileOf(id) })} />}
        />
      )}
      {target?.type === "見る" && !isImage(target.file) && (
        <Dialog open onOpenChange={(open) => !open && close()}>
          <DialogContent className="sm:max-w-3xl">
            <DialogHeader>
              <DialogTitle>{target.file.title}</DialogTitle>
              <DialogDescription>
                {[nameOf(target.file), target.file.memo].filter(Boolean).join("　")}
              </DialogDescription>
            </DialogHeader>
            <Preview file={target.file} />
            <DialogFooter>
              <FileActions onSelect={(type) => setTarget({ ...target, type })} />
            </DialogFooter>
          </DialogContent>
        </Dialog>
      )}
      {target?.type === "直す" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="ファイルを直す"
          fields={fields}
          initial={{
            title: target.file.title,
            folder: String(target.file.patientFileFolderId ?? ""),
            memo: target.file.memo ?? "",
          }}
          onSave={async (values) => {
            await act(UPDATE, { id: target.file.id, input: toInput(values) });
            close();
          }}
        />
      )}
      {/* 同意書として使っているものは、バックエンドが断る（BR-234） */}
      <ConfirmDialog
        open={target?.type === "削除"}
        onOpenChange={(open) => !open && close()}
        title={`「${target?.file.title}」を削除しますか`}
        description="元に戻せません。"
        action="削除する"
        onConfirm={() => act(DELETE, { id: target!.file.id })}
      />
    </PatientLayout>
  );
});

const isImage = ({ mimeType }: PatientFile) => mimeType.startsWith("image/");

function FileActions({ onSelect }: { onSelect: (type: "直す" | "削除") => void }) {
  return (
    <>
      <Button variant="ghost" className="text-problem hover:text-problem" onClick={() => onSelect("削除")}>
        削除
      </Button>
      <Button variant="secondary" onClick={() => onSelect("直す")}>
        タイトルなどを直す
      </Button>
    </>
  );
}

function Thumbnail({ file }: { file: PatientFile }) {
  const Icon = isImage(file) ? ImageIcon : file.mimeType.startsWith("video/") ? FilmIcon : FileIcon;
  return (
    <span className="relative flex h-32 items-center justify-center bg-secondary">
      {isImage(file) ? (
        <Image src={fileUrl(file.storageKey)} alt="" fill unoptimized className="object-cover" />
      ) : (
        <Icon className="size-9 text-muted-foreground" strokeWidth={1.4} aria-hidden />
      )}
    </span>
  );
}

function Preview({ file: { mimeType, storageKey, title } }: { file: PatientFile }) {
  const url = fileUrl(storageKey);
  if (mimeType.startsWith("video/")) return <video src={url} controls className="max-h-120 w-full" />;
  if (mimeType === "application/pdf") return <iframe src={url} title={title} className="h-120 w-full" />;
  return (
    <a href={url} download={title} className="text-info underline">
      「{title}」を保存して開く
    </a>
  );
}
