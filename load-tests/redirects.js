import http from 'k6/http'
import { check } from 'k6'

const baseUrl = __ENV.SHORTLY_BASE_URL || 'http://localhost:8080'
const shortCode = __ENV.SHORT_CODE || 'replace-me'

export const options = {
  maxRedirects: 0,
  scenarios: {
    redirects: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 100),
      timeUnit: '1s',
      duration: __ENV.DURATION || '30s',
      preAllocatedVUs: Number(__ENV.VUS || 20),
      maxVUs: Number(__ENV.MAX_VUS || 1000),
    },
  },
}

export default function () {
  const response = http.get(`${baseUrl}/${shortCode}`, { redirects: 0 })
  check(response, {
    'redirect status is 302': (value) => value.status === 302,
    'location header exists': (value) => Boolean(value.headers.Location),
  })
}
