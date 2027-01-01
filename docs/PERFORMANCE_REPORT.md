# Local measurements

The split demo contains a batch of 600,000 synthetic URLs plus independent smoke fixtures. The initial INSERT took 51.916 seconds. Before the pagination index, PostgreSQL reported 189,634,227 bytes for the database and 54,607,872 bytes of URL indexes. Analytics received 600,000 projection rows via COPY, with no synthetic click flood. One indexed Demo325001 lookup executed in 0.100 ms. The first 20 IDs sorted by creation time and ID initially took 168.722 ms. V8 introduced urls_owner_page and the same query used an index-only scan with zero heap fetches in 0.646 ms. These are individual SQL samples, not API latencies.

| Local Nginx sample | req/s | mean ms | p50 ms | p95 ms | p99 ms |
|---|---:|---:|---:|---:|---:|
| 30 sequential random HEAD | 27.59 | 36.23 | 33.37 | 44.41 | 120.71 |
| 30 sequential repeated HEAD | 55.68 | 17.96 | 18.06 | 23.63 | 24.38 |
| 31 GETs with k6 | 3.10 | 46.62 | 11.21 | 268.80 | 565.17 |

k6 used load-tests/redirects.js targeting http://gateway:8080 on the local Docker network with Demo325001, RATE=3, DURATION=10s, VUS=3 and MAX_VUS=6. All 62 checks passed. Event count, distinct UUIDs and aggregate all reached 35 from four. Each GET disabled following redirects. The initial global options warning was fixed by changing redirects to maxRedirects. No third-party URL was loaded.

A single docker stats sample showed 243.8 MiB for link, 194.9 and 276 MiB for redirects, 468.1 MiB for analytics. This supports only provisional capacity planning. No saturation, single-versus-double throughput, least-connections comparison, sustained CPU profile, Redis hit ratio, Kafka lag profile or AWS performance benchmark was established.
