import { apiClient } from './client';

/** An immutable APK copy already verified and approved by a deployment administrator. */
export interface ApprovedEnrollmentApk {
  id: number;
  versionName: string;
  versionCode: number;
  sha256: string;
  createdAt: number;
  active: boolean;
}

const base = '/private/digiparts-enrollment';

export function listApprovedEnrollmentApks(): Promise<ApprovedEnrollmentApk[]> {
  return apiClient.get<ApprovedEnrollmentApk[]>(base);
}

/** The server verifies the APK and its DigiParts signer before making the copy active. */
export async function approveEnrollmentApk(libraryVersionId: number): Promise<void> {
  await apiClient.post(`${base}/approve/${libraryVersionId}`);
}

export async function activateApprovedEnrollmentApk(id: number): Promise<void> {
  await apiClient.post(`${base}/activate/${id}`);
}
