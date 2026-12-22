/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { Activity } from './Activity';
import type { OrderItem } from './OrderItem';
export type Page_Activity_ = {
  countId?: string;
  current?: string;
  maxLimit?: string;
  optimizeCountSql?: boolean;
  orders?: Array<OrderItem>;
  pages?: string;
  records?: Array<Activity>;
  searchCount?: boolean;
  size?: string;
  total?: string;
};

