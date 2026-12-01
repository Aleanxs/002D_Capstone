import { api } from './api';
/**
 * Crea la transacción en el backend y envía el navegador al formulario de Webpay.
 * Transbank exige un POST con el campo token_ws a la URL que entrega.
 */
export async function payWithWebpay(contractId: string) {
  const { url, token } = await api<{ url: string; token: string; paymentId: string }>(
    '/payments/webpay',
    'POST',
    { contractId, origin: window.location.origin },
  );
  const form = document.createElement('form');
  form.method = 'POST';
  form.action = url;
  const input = document.createElement('input');
  input.type = 'hidden';
  input.name = 'token_ws';
  input.value = token;
  form.appendChild(input);
  document.body.appendChild(form);
  form.submit();
}
