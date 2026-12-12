import { useRef, useState } from 'react';
import { Alert, Badge, Button, Checkbox, FileButton, Group, Modal, ScrollArea, Select, SimpleGrid, Stack, Table, Text, Tooltip } from '@mantine/core';
import { IconFileSpreadsheet, IconUpload, IconAlertTriangle, IconCircleCheck } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, toApiError } from '../api/client';
import type { ImportBatch, ImportIssue, ImportResult, Page } from '../api/types';
import { EmptyState, ErrorAlert, PageHeader, Pager, SectionCard, StatCard, TableSkeleton } from '../components/ui';
import { fmtDateTime, fmtNum } from '../lib/format';

const SEV_COLOR: Record<string, string> = { ERROR: 'red', WARNING: 'orange', INFO: 'blue' };
const STATUS_COLOR: Record<string, string> = { COMPLETED: 'green', COMPLETED_WITH_ERRORS: 'orange', FAILED: 'red', RUNNING: 'blue' };

function IssuesModal({ batch, onClose }: { batch: ImportBatch | null; onClose: () => void }) {
  const [severity, setSeverity] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const { data, loading, error } = useFetch<Page<ImportIssue>>(batch ? `/import/batches/${batch.batchId}/issues` : null, { severity, page, size: 20 });
  return (
    <Modal opened={!!batch} onClose={onClose} size="xl" title={batch ? `Issues of import #${batch.batchId} — ${batch.fileName}` : ''}>
      <Group mb="sm">
        <Select label="Severity" placeholder="All" clearable data={['ERROR', 'WARNING', 'INFO']} value={severity} onChange={(v) => { setSeverity(v); setPage(0); }} w={160} />
      </Group>
      <ErrorAlert error={error} />
      {loading && !data ? <TableSkeleton cols={6} /> : !data?.items.length ? <EmptyState title="No issues" message="This import produced no data-quality issue." /> : (
        <ScrollArea>
          <Table miw={760}>
            <Table.Thead>
              <Table.Tr><Table.Th>Sheet</Table.Th><Table.Th>Row</Table.Th><Table.Th>Field</Table.Th><Table.Th>Severity</Table.Th><Table.Th>Message</Table.Th><Table.Th>Raw value</Table.Th></Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {data.items.map((i, k) => (
                <Table.Tr key={k}>
                  <Table.Td>{i.sheet}</Table.Td>
                  <Table.Td>{i.rowNumber ?? '—'}</Table.Td>
                  <Table.Td>{i.field ?? '—'}</Table.Td>
                  <Table.Td><Badge size="sm" variant="light" color={SEV_COLOR[i.severity] ?? 'gray'}>{i.severity}</Badge></Table.Td>
                  <Table.Td maw={380}><Text size="sm">{i.message}</Text><Text size="xs" c="dimmed">{i.code}</Text></Table.Td>
                  <Table.Td maw={160}><Text size="sm" className="mono" lineClamp={2}>{i.rawValue ?? ''}</Text></Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </ScrollArea>
      )}
      {data && data.total > 20 && <Pager page={page} size={20} total={data.total} onPage={setPage} />}
    </Modal>
  );
}

export default function ImportPage() {
  const { data, error, loading, reload } = useFetch<ImportBatch[]>('/import/batches');
  const [file, setFile] = useState<File | null>(null);
  const [force, setForce] = useState(false);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<ImportResult | null>(null);
  const [uploadError, setUploadError] = useState<{ code: string; message: string } | null>(null);
  const [issuesOf, setIssuesOf] = useState<ImportBatch | null>(null);
  const resetRef = useRef<() => void>(null);
  const batches = Array.isArray(data) ? data : ((data as unknown as Page<ImportBatch> | null)?.items ?? []);

  const upload = async () => {
    if (!file) return;
    setBusy(true);
    setUploadError(null);
    setResult(null);
    const fd = new FormData();
    fd.append('file', file);
    try {
      const res = await api.post<ImportResult>('/import', fd, { params: { force }, timeout: 300000 });
      setResult(res.data);
      setFile(null);
      resetRef.current?.();
      reload(true);
    } catch (e) {
      setUploadError(toApiError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="Data import" subtitle="Load the Excel workbook (Employees, Departments, Schedules, Attendance sheets)" />
      <SectionCard title="Import a workbook">
        <Stack>
          <Group align="center">
            <FileButton onChange={setFile} accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" resetRef={resetRef}>
              {(props) => <Button variant="default" leftSection={<IconFileSpreadsheet size={16} />} {...props}>Choose .xlsx file</Button>}
            </FileButton>
            <Text size="sm" c={file ? undefined : 'dimmed'}>{file ? `${file.name} (${(file.size / 1024).toFixed(0)} KB)` : 'No file selected'}</Text>
          </Group>
          <Tooltip label="Re-import a file that was already imported (same SHA-256). Existing corrected records are kept." multiline w={300}>
            <Checkbox label="Force re-import of an identical file" checked={force} onChange={(e) => setForce(e.currentTarget.checked)} w="fit-content" />
          </Tooltip>
          <Group>
            <Button leftSection={<IconUpload size={16} />} onClick={upload} loading={busy} disabled={!file}>Import</Button>
          </Group>
          {uploadError && (
            <Alert color={uploadError.code === 'DUPLICATE_IMPORT' ? 'orange' : 'red'} icon={<IconAlertTriangle size={18} />} title={uploadError.code === 'DUPLICATE_IMPORT' ? 'Already imported' : 'Import failed'}>
              {uploadError.message}
              {uploadError.code === 'DUPLICATE_IMPORT' && <Text size="sm" mt={4}>Tick “Force re-import” to load it again.</Text>}
            </Alert>
          )}
          {result && (
            <Alert color={result.status === 'COMPLETED' ? 'teal' : 'orange'} icon={<IconCircleCheck size={18} />} title={`Import #${result.batchId}: ${result.status.replace(/_/g, ' ').toLowerCase()}`}>
              <Text size="sm">{result.message}</Text>
              <SimpleGrid cols={{ base: 2, sm: 5 }} mt="sm">
                {Object.entries(result.counts).map(([k, v]) => (
                  <div key={k}><Text size="xs" c="dimmed" tt="capitalize">{k}</Text><Text fw={700}>{fmtNum(v)}</Text></div>
                ))}
              </SimpleGrid>
              {result.missingValues.length > 0 && (
                <Text size="xs" mt="sm">Blank values: {result.missingValues.map((m) => `${m.sheet}.${m.field} (${m.blank})`).join(', ')}</Text>
              )}
            </Alert>
          )}
        </Stack>
      </SectionCard>

      {batches[0] && (
        <SimpleGrid cols={{ base: 2, md: 4 }} my="md">
          <StatCard label="Last import" value={`#${batches[0].batchId}`} hint={fmtDateTime(batches[0].finishedAt ?? batches[0].startedAt)} />
          <StatCard label="Records" value={fmtNum(batches[0].recordsCount)} hint={`${batches[0].recordsSkipped} skipped`} />
          <StatCard label="Employees" value={fmtNum(batches[0].employeesCount)} hint={`${batches[0].departmentsCount} departments · ${batches[0].schedulesCount} schedules`} />
          <StatCard label="Issues" value={batches[0].errorsCount + batches[0].warningsCount} hint={`${batches[0].errorsCount} errors · ${batches[0].warningsCount} warnings`} color="orange" />
        </SimpleGrid>
      )}

      <SectionCard title="Import history">
        <ErrorAlert error={error} />
        {loading && !data ? <TableSkeleton cols={7} /> : batches.length === 0 ? <EmptyState title="No import yet" /> : (
          <ScrollArea>
            <Table miw={980}>
              <Table.Thead>
                <Table.Tr><Table.Th>#</Table.Th><Table.Th>File</Table.Th><Table.Th>Status</Table.Th><Table.Th>Loaded</Table.Th><Table.Th>Issues</Table.Th><Table.Th>By</Table.Th><Table.Th>When</Table.Th><Table.Th /></Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {batches.map((b) => (
                  <Table.Tr key={b.batchId}>
                    <Table.Td>{b.batchId}</Table.Td>
                    <Table.Td>
                      <Text size="sm" fw={500}>{b.fileName}</Text>
                      <Tooltip label={b.fileSha256}><Text size="xs" c="dimmed" className="mono">sha256 {b.fileSha256.slice(0, 12)}…</Text></Tooltip>
                    </Table.Td>
                    <Table.Td>
                      <Group gap={4}>
                        <Badge variant="light" color={STATUS_COLOR[b.status] ?? 'gray'}>{b.status.replace(/_/g, ' ').toLowerCase()}</Badge>
                        {b.forced && <Badge variant="outline" color="gray" size="sm">forced</Badge>}
                      </Group>
                    </Table.Td>
                    <Table.Td><Text size="sm">{fmtNum(b.recordsCount)} records · {b.employeesCount} employees</Text><Text size="xs" c="dimmed" lineClamp={1} maw={320}>{b.summary}</Text></Table.Td>
                    <Table.Td>
                      <Group gap={4}>
                        {b.errorsCount > 0 && <Badge color="red" variant="light" size="sm">{b.errorsCount} errors</Badge>}
                        <Badge color="orange" variant="light" size="sm">{b.warningsCount} warnings</Badge>
                      </Group>
                    </Table.Td>
                    <Table.Td>{b.importedBy ?? '—'}</Table.Td>
                    <Table.Td><Text size="sm">{fmtDateTime(b.startedAt)}</Text></Table.Td>
                    <Table.Td><Button size="xs" variant="default" onClick={() => setIssuesOf(b)}>Issues</Button></Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
      </SectionCard>
      <IssuesModal batch={issuesOf} onClose={() => setIssuesOf(null)} />
    </>
  );
}
