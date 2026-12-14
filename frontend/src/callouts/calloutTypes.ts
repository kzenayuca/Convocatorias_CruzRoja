/** Contrato de GET /callouts, /callouts/:id y /schedule. Los opcionales admiten datos históricos. */
export interface PositionCount {
  position: string;
  required: number;
  filled: number;
}

export interface OwnEnrollment {
  id: string;
  status: string;
  position: string;
}

export interface CalloutSummary {
  id: string;
  title: string;
  description: string | null;
  start_at: string;
  end_at: string;
  deadline: string | null;
  location: string | null;
  requirements: string | null;
  status: string;
  kind: string;
  area: string;
  contact: string;
  responsible_id: string | null;
  created_by: string | null;
  opened_at: string | null;
  closed_at: string | null;
  observations: string | null;
  service_code: string | null;
  service_type: string;
  service_category: string | null;
  code_year: number | null;
  code_sequence: number | null;
  code_created_at: string | null;
  total_volunteers: number;
  socorrista_slots: number;
  graduate_slots: number;
  trainee_slots: number;
  radio_slots: number;
  pilot_slots: number;
  planned_hours: number | null;
  has_photo: boolean;
  photo_uploaded_at: string | null;
  responsible_name: string | null;
  positions: PositionCount[];
  can_edit: boolean;
  can_operate: boolean;
  can_view_team: boolean;
  can_upload_photo: boolean;
  eligible_positions: string[];
  my_enrollment: OwnEnrollment | null;
  coverage: string;
  execution: string;
}

// Listado y detalle comparten deliberadamente el mismo JSON plano.
export type CalloutDetail = CalloutSummary;
