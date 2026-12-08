import type { UseQueryResult } from '@tanstack/react-query';
import { describeError } from '@woorizip/core';
import type { ReactNode } from 'react';
import { EmptyState, ErrorState, LoadingState } from './StateView';

type Props<T> = {
  query: UseQueryResult<T>;
  /** 내용이 비었는지. 비었으면 empty를 보여 준다. */
  isEmpty?: (data: T) => boolean;
  empty?: { title: string; message?: string; action?: { label: string; onPress: () => void } };
  children: (data: T) => ReactNode;
};

/**
 * 서버에서 불러오는 화면의 공통 틀. 불러오는 중, 불러오지 못함, 비어 있음, 내용을 한곳에서 나눈다. 불러오지 못하면 빈 화면
 * 대신 오류 문구(packages/core의 오류 표)와 다시 시도 단추를 보여 준다(A-77, ADR 0015).
 */
export function QueryView<T>({ query, isEmpty, empty, children }: Props<T>) {
  if (query.isPending) {
    return <LoadingState />;
  }
  if (query.isError) {
    return <ErrorState message={describeError(query.error).message} onRetry={() => void query.refetch()} />;
  }
  if (empty !== undefined && isEmpty?.(query.data)) {
    return <EmptyState title={empty.title} message={empty.message} action={empty.action} />;
  }
  return <>{children(query.data)}</>;
}
