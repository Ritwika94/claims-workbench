import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import { ErrorBanner, Field, Modal } from './ui';

export function NewClaimDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (id: number) => void }) {
  const qc = useQueryClient();
  const [f, setF] = useState({
    policyNumber: '', claimantName: '', claimantEmail: '', claimantPhone: '', type: 'MOTOR',
    lossDate: new Date().toISOString().slice(0, 10), lossLocation: '', description: '', priority: 'NORMAL',
  });
  const m = useMutation({
    mutationFn: () => api.createClaim({ ...f, claimantEmail: f.claimantEmail || null, claimantPhone: f.claimantPhone || null }),
    onSuccess: (c) => { qc.invalidateQueries({ queryKey: ['claims'] }); qc.invalidateQueries({ queryKey: ['dashboard'] }); onCreated(c.summary.id); },
  });
  const up = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  return (
    <Modal title="Register new claim" onClose={onClose}>
      <form onSubmit={(e) => { e.preventDefault(); m.mutate(); }} className="form-grid">
        <Field label="Policy number"><input required value={f.policyNumber} onChange={up('policyNumber')} placeholder="POL-SG-00001" /></Field>
        <Field label="Claim type">
          <select value={f.type} onChange={up('type')}><option value="MOTOR">Motor</option><option value="PROPERTY">Property</option></select>
        </Field>
        <Field label="Claimant name"><input required value={f.claimantName} onChange={up('claimantName')} /></Field>
        <Field label="Priority">
          <select value={f.priority} onChange={up('priority')}>{['LOW', 'NORMAL', 'HIGH', 'URGENT'].map((p) => <option key={p}>{p}</option>)}</select>
        </Field>
        <Field label="Email"><input type="email" value={f.claimantEmail} onChange={up('claimantEmail')} /></Field>
        <Field label="Phone"><input value={f.claimantPhone} onChange={up('claimantPhone')} /></Field>
        <Field label="Date of loss"><input required type="date" value={f.lossDate} onChange={up('lossDate')} /></Field>
        <Field label="Location"><input value={f.lossLocation} onChange={up('lossLocation')} /></Field>
        <div className="full"><Field label="What happened (min 10 characters)">
          <textarea required minLength={10} rows={3} value={f.description} onChange={up('description')} />
        </Field></div>
        <div className="full"><ErrorBanner error={m.error} /></div>
        <div className="full actions">
          <button type="button" onClick={onClose}>Cancel</button>
          <button className="primary" disabled={m.isPending}>{m.isPending ? 'Registering…' : 'Register claim'}</button>
        </div>
      </form>
    </Modal>
  );
}
