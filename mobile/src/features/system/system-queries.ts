import { graphql } from '@/graphql';

export const PingQuery = graphql(`
  query Ping {
    ping
    appInfo {
      serverVersion
    }
  }
`);
