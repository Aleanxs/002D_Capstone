'use client';
import { useEffect, useState } from 'react';
import { CreditCard, Wallet, Landmark, PiggyBank, CheckCircle2, XCircle } from 'lucide-react';
import { useWorkspace } from '@/components/workspace';
import { Badge, Button, Empty, Field, Modal, Stat } from '@/components/ui';
import { api } from '@/lib/api';
import { date, money, payoutLabels, period, plural } from '@/lib/format';
import type { Payment, PayoutAccount, PayoutSummary } from '@/lib/types';

const sum = (list: Payment[], pick: (p: Payment) => number) =>
  list.reduce((total, p) => total + pick(p), 0);

export function PaymentsPanel() {
  const { data } = useWorkspace();
  if (data.user.role === 'ADMIN') return <AdminPayments />;
  if (data.user.role === 'FURGONISTA') return <DriverPayments />;
  return <GuardianPayments />;
}

const results: Record<string, { title: string; text: string; ok: boolean }> = {
  aprobado: {
    title: 'Pago aprobado',
    text: 'Webpay confirmó tu pago. Ya aparece en tu historial.',
    ok: true,
  },
  rechazado: {
    title: 'El pago fue rechazado',
    text: 'Tu banco o Webpay rechazó la transacción. No se hizo ningún cobro. Puedes intentarlo de nuevo.',
    ok: false,
  },
  anulado: {
    title: 'Pago cancelado',
    text: 'Saliste de Webpay o se acabó el tiempo. No se hizo ningún cobro.',
    ok: false,
  },
  error: {
    title: 'No pudimos confirmar el pago',
    text: 'Revisa tu historial en unos minutos. Si aparece un cargo sin pago aprobado, contacta a FurgonApp.',
    ok: false,
  },
};

function GuardianPayments() {
  const { data } = useWorkspace();
  const [result, setResult] = useState<string | null>(null);
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    setResult(params.get('resultado'));
  }, []);
  const payments = data.payments ?? [];
  const paid = payments.filter((p) => p.status === 'PAGADO');
  const banner = result ? results[result] : null;
  return (
    <>
      {banner && (
        <div className={`payment-result ${banner.ok ? 'ok' : 'fail'}`} role="status">
          {banner.ok ? <CheckCircle2 size={26} /> : <XCircle size={26} />}
          <div>
            <strong>{banner.title}</strong>
            <p>{banner.text}</p>
          </div>
        </div>
      )}
      <div className="stats-grid">
        <Stat
          label="Pagos aprobados"
          value={paid.length}
          foot="Mensualidades pagadas con Webpay"
          icon={<CreditCard size={20} />}
        />
        <Stat
          label="Total pagado"
          value={money(sum(paid, (p) => p.amount))}
          foot="Incluye todos tus contratos"
          icon={<Wallet size={20} />}
        />
      </div>
      <div className="section-title">
        <div>
          <h2>Historial de pagos</h2>
          <p>Para pagar un mes, ve a Mis contratos y presiona «Pagar».</p>
        </div>
      </div>
      {!payments.length ? (
        <Empty title="Aún no tienes pagos">Tus pagos con Webpay aparecerán aquí.</Empty>
      ) : (
        <div className="table-wrap panel">
          <table>
            <thead>
              <tr>
                <th>Fecha</th>
                <th>Furgonista</th>
                <th>Mes</th>
                <th>Monto</th>
                <th>Estado</th>
                <th>Comprobante</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>{date(p.createdAt)}</td>
                  <td>
                    <strong>{p.driverName}</strong>
                    <small>{p.institutionName}</small>
                  </td>
                  <td>{period(p.period)}</td>
                  <td>{money(p.amount)}</td>
                  <td>
                    <Badge status={p.status} />
                  </td>
                  <td>
                    {p.status === 'PAGADO' ? (
                      <>
                        Orden {p.buyOrder}
                        <small>
                          Autorización {p.authorizationCode} · tarjeta **** {p.cardLastDigits}
                        </small>
                      </>
                    ) : (
                      '—'
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

function DriverPayments() {
  const { data } = useWorkspace();
  const payments = data.payments ?? [];
  const pending = payments.filter((p) => p.payoutStatus === 'POR_PAGAR');
  const transferred = payments.filter((p) => p.payoutStatus === 'PAGADO');
  return (
    <>
      <div className="stats-grid">
        <Stat
          label="Cobrado a apoderados"
          value={money(sum(payments, (p) => p.amount))}
          foot={plural(payments.length, 'pago aprobado', 'pagos aprobados')}
          icon={<CreditCard size={20} />}
        />
        <Stat
          label="Comisión FurgonApp"
          value={money(sum(payments, (p) => p.commissionAmount))}
          foot={`${data.commissionPercentage}% de cada pago`}
          icon={<PiggyBank size={20} />}
        />
        <Stat
          label="Por recibir"
          value={money(sum(pending, (p) => p.driverAmount))}
          foot="Te lo transferimos en la próxima liquidación"
          icon={<Wallet size={20} />}
        />
        <Stat
          label="Ya transferido"
          value={money(sum(transferred, (p) => p.driverAmount))}
          foot="Depositado en tu cuenta"
          icon={<Landmark size={20} />}
        />
      </div>
      <AccountForm />
      <div className="section-title">
        <div>
          <h2>Pagos recibidos</h2>
          <p>Lo que paga cada apoderado, la comisión y lo que recibes tú.</p>
        </div>
      </div>
      {!payments.length ? (
        <Empty title="Todavía no hay pagos">
          Cuando un apoderado pague con Webpay, aparecerá aquí.
        </Empty>
      ) : (
        <div className="table-wrap panel">
          <table>
            <thead>
              <tr>
                <th>Fecha</th>
                <th>Apoderado</th>
                <th>Mes</th>
                <th>Pagado</th>
                <th>Comisión</th>
                <th>Para ti</th>
                <th>Transferencia</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>{date(p.paidAt ?? p.createdAt)}</td>
                  <td>
                    <strong>{p.guardianName}</strong>
                    <small>{p.institutionName}</small>
                  </td>
                  <td>{period(p.period)}</td>
                  <td>{money(p.amount)}</td>
                  <td>
                    {money(p.commissionAmount)}
                    <small>{p.commissionPercentage}%</small>
                  </td>
                  <td>
                    <strong>{money(p.driverAmount)}</strong>
                  </td>
                  <td>
                    <Badge status={p.payoutStatus === 'PAGADO' ? 'PAGADO' : 'PENDIENTE'}>
                      {payoutLabels[p.payoutStatus]}
                    </Badge>
                    {p.payoutReference && <small>Ref. {p.payoutReference}</small>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

const emptyAccount: PayoutAccount = {
  bank: '',
  accountType: 'Cuenta corriente',
  accountNumber: '',
  holderName: '',
  holderRut: '',
  email: '',
};

function AccountForm() {
  const { data, run, busy } = useWorkspace();
  const [form, setForm] = useState<PayoutAccount>(data.payoutAccount ?? emptyAccount);
  const input = (key: keyof PayoutAccount, label: string, extra = {}) => (
    <Field label={label}>
      <input
        required
        value={form[key]}
        onChange={(e) => setForm({ ...form, [key]: e.target.value })}
        {...extra}
      />
    </Field>
  );
  return (
    <form
      className="panel form-panel"
      onSubmit={(e) => {
        e.preventDefault();
        run(() => api('/payments/payout-account', 'PUT', form), 'Cuenta bancaria guardada');
      }}
    >
      <div className="panel-title">
        <h3>Cuenta para recibir tus pagos</h3>
        <p>
          {data.payoutAccount
            ? 'Aquí te transferimos lo recaudado, descontada la comisión.'
            : 'Agrega tu cuenta para que FurgonApp pueda transferirte lo recaudado.'}
        </p>
      </div>
      <div className="form-grid">
        {input('bank', 'Banco', { maxLength: 100, placeholder: 'BancoEstado' })}
        <Field label="Tipo de cuenta">
          <select
            value={form.accountType}
            onChange={(e) => setForm({ ...form, accountType: e.target.value })}
          >
            <option>Cuenta corriente</option>
            <option>Cuenta vista</option>
            <option>Cuenta RUT</option>
            <option>Cuenta de ahorro</option>
          </select>
        </Field>
        {input('accountNumber', 'Número de cuenta', {
          pattern: '[0-9-]{4,30}',
          inputMode: 'numeric',
        })}
        {input('holderName', 'Nombre del titular', { maxLength: 150 })}
        {input('holderRut', 'RUT del titular', {
          pattern: '[0-9]{1,2}\\.?[0-9]{3}\\.?[0-9]{3}-[0-9kK]',
          placeholder: '12.345.678-5',
        })}
        {input('email', 'Correo para el aviso', { type: 'email', maxLength: 255 })}
      </div>
      <div className="form-footer">
        <Button disabled={busy}>Guardar cuenta</Button>
      </div>
    </form>
  );
}

function AdminPayments() {
  const { data, run, busy } = useWorkspace();
  const [payout, setPayout] = useState<PayoutSummary | null>(null);
  const [reference, setReference] = useState('');
  const payments = data.payments ?? [];
  const paid = payments.filter((p) => p.status === 'PAGADO');
  const payouts = data.payouts ?? [];
  return (
    <>
      <div className="stats-grid">
        <Stat
          label="Recaudado"
          value={money(sum(paid, (p) => p.amount))}
          foot={`${plural(paid.length, 'pago aprobado', 'pagos aprobados')} por Webpay`}
          icon={<CreditCard size={20} />}
        />
        <Stat
          label="Comisión de la plataforma"
          value={money(sum(paid, (p) => p.commissionAmount))}
          foot={`${data.commissionPercentage}% de cada pago`}
          icon={<PiggyBank size={20} />}
        />
        <Stat
          label="Por transferir"
          value={money(payouts.reduce((t, p) => t + p.pendingAmount, 0))}
          foot="Deuda con furgonistas"
          icon={<Wallet size={20} />}
        />
        <Stat
          label="Transferido"
          value={money(payouts.reduce((t, p) => t + p.paidOutAmount, 0))}
          foot="Liquidado a furgonistas"
          icon={<Landmark size={20} />}
        />
      </div>
      <div className="section-title">
        <div>
          <h2>Liquidaciones a furgonistas</h2>
          <p>Transfiere desde la cuenta de FurgonApp y registra aquí el número de la transferencia.</p>
        </div>
      </div>
      {!payouts.length ? (
        <Empty title="Sin pagos aprobados">Cuando haya pagos, verás cuánto debes a cada furgonista.</Empty>
      ) : (
        <div className="table-wrap panel">
          <table>
            <thead>
              <tr>
                <th>Furgonista</th>
                <th>Cuenta</th>
                <th>Por transferir</th>
                <th>Transferido</th>
                <th>Comisión</th>
                <th>Acción</th>
              </tr>
            </thead>
            <tbody>
              {payouts.map((p) => (
                <tr key={p.driverId}>
                  <td>
                    <strong>{p.driverName}</strong>
                    <small>{plural(p.pendingCount, 'pago pendiente', 'pagos pendientes')}</small>
                  </td>
                  <td>
                    {p.account ? (
                      <>
                        {p.account.bank} · {p.account.accountType}
                        <small>
                          N° {p.account.accountNumber} · {p.account.holderName} ·{' '}
                          {p.account.holderRut}
                        </small>
                      </>
                    ) : (
                      <Badge status="PENDIENTE">Sin cuenta registrada</Badge>
                    )}
                  </td>
                  <td>
                    <strong>{money(p.pendingAmount)}</strong>
                  </td>
                  <td>{money(p.paidOutAmount)}</td>
                  <td>{money(p.commissionAmount)}</td>
                  <td>
                    <Button
                      variant="secondary"
                      disabled={busy || p.pendingAmount <= 0}
                      onClick={() => {
                        setReference('');
                        setPayout(p);
                      }}
                    >
                      Registrar transferencia
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <div className="section-title">
        <div>
          <h2>Todos los pagos</h2>
          <p>Incluye intentos rechazados o cancelados en Webpay.</p>
        </div>
      </div>
      {!payments.length ? (
        <Empty title="Aún no hay pagos" />
      ) : (
        <div className="table-wrap panel">
          <table>
            <thead>
              <tr>
                <th>Fecha</th>
                <th>Apoderado</th>
                <th>Furgonista</th>
                <th>Mes</th>
                <th>Monto</th>
                <th>Comisión</th>
                <th>Estado</th>
                <th>Liquidación</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>
                    {date(p.createdAt)}
                    <small>{p.buyOrder}</small>
                  </td>
                  <td>{p.guardianName}</td>
                  <td>{p.driverName}</td>
                  <td>{period(p.period)}</td>
                  <td>{money(p.amount)}</td>
                  <td>{p.status === 'PAGADO' ? money(p.commissionAmount) : '—'}</td>
                  <td>
                    <Badge status={p.status} />
                  </td>
                  <td>
                    {payoutLabels[p.payoutStatus]}
                    {p.payoutReference && <small>Ref. {p.payoutReference}</small>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {payout && (
        <Modal title="Registrar transferencia" onClose={() => setPayout(null)}>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              if (
                await run(
                  () => api(`/admin/payouts/${payout.driverId}`, 'POST', { reference }),
                  'Transferencia registrada',
                )
              )
                setPayout(null);
            }}
          >
            <p>
              Transfiere <strong>{money(payout.pendingAmount)}</strong> a {payout.driverName}
              {payout.account
                ? ` (${payout.account.bank}, ${payout.account.accountType} N° ${payout.account.accountNumber}, RUT ${payout.account.holderRut})`
                : ' (aún no registra una cuenta bancaria)'}
              . Luego anota el número de la transferencia.
            </p>
            <Field label="N° o referencia de la transferencia">
              <input
                required
                maxLength={255}
                value={reference}
                onChange={(e) => setReference(e.target.value)}
              />
            </Field>
            <div className="modal-actions">
              <Button variant="secondary" type="button" onClick={() => setPayout(null)}>
                Volver
              </Button>
              <Button disabled={busy}>Marcar como transferido</Button>
            </div>
          </form>
        </Modal>
      )}
    </>
  );
}
