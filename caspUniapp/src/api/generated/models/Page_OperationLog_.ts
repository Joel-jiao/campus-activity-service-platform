/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { OperationLog } from './OperationLog';
import type { OrderItem } from './OrderItem';
export type Page_OperationLog_ = {
  countId?: string;
  current?: string;
  maxLimit?: string;
  optimizeCountSql?: boolean;
  orders?: Array<OrderItem>;
  pages?: string;
  records?: Array<OperationLog>;
  searchCount?: boolean;
  size?: string;
  total?: string;
};

