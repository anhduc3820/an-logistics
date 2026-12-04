import { QueryClientProvider } from '@tanstack/react-query';
import { RouterProvider } from '@tanstack/react-router';
import { TmsThemeProvider } from '@tms/ui';
import { useEffect } from 'react';
import { queryClient, setUnauthorizedListener } from './lib/api';
import { router } from './router';

export function App() {
  useEffect(() => {
    setUnauthorizedListener((problem) => {
      if (router.state.location.pathname !== '/login') {
        void router.navigate({
          to: '/login',
          search: { reason: problem.code },
        });
      }
    });
    return () => {
      setUnauthorizedListener(null);
    };
  }, []);

  return (
    <TmsThemeProvider>
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    </TmsThemeProvider>
  );
}
