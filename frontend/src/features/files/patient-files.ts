import { graphql } from "@/gql";
import type { PatientFileInput, PatientFilesQuery } from "@/gql/graphql";
import { uploadFile } from "@/lib/api";
import { withoutHeic } from "@/lib/photo";
import { useAction, useData } from "@/lib/query";

const PATIENT_FILES = graphql(`
  query PatientFiles($patientId: Long!) {
    patientFiles(patientId: $patientId) {
      id
      title
      memo
      mimeType
      storageKey
      uploadedAt
      patientFileFolderId
    }
  }
`);

const SAVE_FILE = graphql(`
  mutation SavePatientFile($patientId: Long!, $storageKey: String!, $input: PatientFileInput!) {
    savePatientFile(patientId: $patientId, storageKey: $storageKey, input: $input) {
      id
    }
  }
`);

export type PatientFile = PatientFilesQuery["patientFiles"][number];

/** 患者のファイル。診療録に入れた図と写真も含む */
export const usePatientFiles = (patientId: number, options?: { enabled: boolean }) =>
  useData(PATIENT_FILES, { patientId }, options);

/** 中身を送ってから、患者のファイルとして保存する。番号を返す */
export function useSavePatientFile() {
  const act = useAction();
  return async (patientId: number, file: File, input: PatientFileInput) => {
    const { key } = await uploadFile(await withoutHeic(file));
    const { savePatientFile } = await act(SAVE_FILE, { patientId, storageKey: key, input });
    return savePatientFile.id;
  };
}
