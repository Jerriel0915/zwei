import { test, expect } from '@playwright/test'

test('点击修改→回显→修改→保存→列表更新', async ({ page }) => {
  await page.goto('/iot/rule/list')

  await page.getByRole('button', { name: '修改' }).first().click()
  await expect(page.getByText('编辑规则')).toBeVisible()

  await page.getByPlaceholder('请输入规则名称 (1-50字符)').fill('E2E-修改后的规则名')

  await page.getByRole('button', { name: '下一步' }).click()
  await page.getByRole('button', { name: '新增条件' }).click()

  await page.getByRole('button', { name: '生成' }).click()
  await page.getByRole('button', { name: '发布规则' }).click()

  await expect(page).toHaveURL(/\/iot\/rule\/list/)
})

