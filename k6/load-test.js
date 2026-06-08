import http from 'k6/http';
import { check, sleep } from 'k6';

// TOPO DA PIRÂMIDE — teste de PERFORMANCE / carga (não-funcional).
//
// Executado FORA do Maven, com k6, contra o serviço já implantado.
// URL base parametrizada via variável de ambiente BASE_URL.
//   k6 run -e BASE_URL=http://localhost:8080 k6/load-test.js

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export const options = {
  // Perfil de carga: sobe até 20 VUs em 30s, mantém o patamar por 1m,
  // e faz ramp-down em 10s.
  stages: [
    { duration: '30s', target: 20 }, // ramp-up
    { duration: '1m', target: 20 },  // patamar estável
    { duration: '10s', target: 0 },  // ramp-down
  ],
  // Thresholds = PORTÃO DE QUALIDADE. Se violados, o k6 sai com código != 0
  // e o job de performance FALHA.
  thresholds: {
    http_req_duration: ['p(95)<500'], // 95% das requisições abaixo de 500ms
    http_req_failed: ['rate<0.01'],   // menos de 1% de erros
  },
};

export default function () {
  // Exercita GET /products (lista)
  const listRes = http.get(`${BASE_URL}/products`);
  check(listRes, {
    'GET /products status 200': (r) => r.status === 200,
  });

  // Exercita GET /products/{id}
  const byIdRes = http.get(`${BASE_URL}/products/1`);
  check(byIdRes, {
    'GET /products/{id} respondeu': (r) => r.status === 200 || r.status === 404,
  });

  sleep(1);
}
