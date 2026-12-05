import { useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { api } from '../../lib/api';

export type CurrentUser = components['schemas']['LoginResponse'];

export function useMe() {
  return useQuery<CurrentUser | null, ApiError>({
    queryKey: ['me'],
    retry: false,
    staleTime: 60_000,
    queryFn: async () => {
      const res = await api.GET('/api/v1/me');
      if (res.response.status === 401) {
        return null;
      }
      return unwrapResponse(res);
    },
  });
}
