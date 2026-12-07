import assert from 'node:assert/strict'
import test from 'node:test'
import { addMoney, formatMoney, splitMoney } from '../src/shared/money.ts'

test('splitMoney splits whole thousands and two-digit decimals', () => {
  assert.deepEqual(splitMoney('4218.5'), { whole: '4,218', decimals: '.50' })
  assert.deepEqual(splitMoney('352.50'), { whole: '352', decimals: '.50' })
  assert.deepEqual(splitMoney('0'), { whole: '0', decimals: '.00' })
})

test('addMoney and formatMoney preserve exact decimal precision', () => {
  assert.equal(addMoney('0.10', '0.20'), '0.30')
  assert.equal(
    formatMoney('4218.5', { includeCurrency: true }),
    '4,218.50 EGP',
  )
})
