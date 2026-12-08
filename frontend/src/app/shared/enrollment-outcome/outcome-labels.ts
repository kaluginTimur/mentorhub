import { EnrollmentOutcome } from '../../core/api/models/enrollment-outcome';

export const OUTCOME_LABELS: Record<EnrollmentOutcome, string> = {
  GRADUATED: 'Graduated',
  EXPELLED: 'Expelled',
  WITHDRAWN: 'Withdrawn',
};
