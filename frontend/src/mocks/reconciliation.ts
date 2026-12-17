import { http, HttpResponse } from 'msw'
import { MOCK_RECONCILIATION } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type { ReconciliationReportDto } from '@/shared/api/types/reconciliation'

const PATH = '/api/v1/support/reconciliation'

// Reports imported during this session; a new import is added to the front of the list.
const reportsState: ReconciliationReportDto[] = [...MOCK_RECONCILIATION]

export const reconciliationHandlers = [
  http.get(`${PATH}/reports`, async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated reconciliation error', `${PATH}/reports`)
    }
    if (scenario === 'empty') {
      return HttpResponse.json([])
    }
    const url = new URL(request.url)
    const businessDate = url.searchParams.get('businessDate')
    const billerCode = url.searchParams.get('billerCode')
    return HttpResponse.json(
      reportsState
        .filter((report) => !businessDate || report.businessDate === businessDate)
        .filter((report) => !billerCode || report.billerCode === billerCode)
        .sort((a, b) => b.businessDate.localeCompare(a.businessDate)),
    )
  }),

  http.get(`${PATH}/reports/:reportId`, async ({ params }) => {
    await mockDelay()
    const report = reportsState.find((item) => item.id === params.reportId)
    if (!report) {
      return problemResponse(404, 'REPORT_NOT_FOUND', 'Not Found', 'Reconciliation report not found', PATH)
    }
    return HttpResponse.json(report)
  }),

  http.post(`${PATH}/import`, async ({ request }) => {
    await mockDelay()
    const path = `${PATH}/import`
    const form = await request.formData()
    const billerCode = String(form.get('billerCode') ?? '')
    const businessDate = String(form.get('businessDate') ?? '')
    const file = form.get('file')
    if (!(file instanceof File) || file.size === 0) {
      return problemResponse(422, 'INVALID_SETTLEMENT_CSV', 'Unprocessable Entity', 'Uploaded settlement CSV file must not be empty', path)
    }
    if (reportsState.some((report) => report.billerCode === billerCode && report.businessDate === businessDate)) {
      return problemResponse(
        409,
        'SETTLEMENT_ALREADY_RECONCILED',
        'Conflict',
        'This biller and business date were already reconciled',
        path,
      )
    }
    // Mock comparison: every data row counts as matched. The real comparison runs on the backend.
    const text = await file.text()
    const rows = text.split(/\r?\n/).slice(1).filter((line) => line.trim() !== '').length
    const report: ReconciliationReportDto = {
      id: crypto.randomUUID(),
      billerCode,
      businessDate,
      fileName: file.name,
      totalSettlementRecords: rows,
      totalPaylinkRecords: rows,
      matchedCount: rows,
      mismatchCount: 0,
      status: 'MATCHED',
      createdAt: new Date().toISOString(),
      differences: [],
    }
    reportsState.unshift(report)
    return HttpResponse.json(report)
  }),
]
