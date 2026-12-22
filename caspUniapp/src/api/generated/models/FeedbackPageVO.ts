/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { FeedbackScoreDistVO } from './FeedbackScoreDistVO';
import type { FeedbackVO } from './FeedbackVO';
import type { OrderItem } from './OrderItem';
export type FeedbackPageVO = {
  avgScore?: number;
  countId?: string;
  current?: string;
  maxLimit?: string;
  optimizeCountSql?: boolean;
  orders?: Array<OrderItem>;
  pages?: string;
  records?: Array<FeedbackVO>;
  scoreDistribution?: Array<FeedbackScoreDistVO>;
  searchCount?: boolean;
  size?: string;
  total?: string;
  totalCount?: string;
};

