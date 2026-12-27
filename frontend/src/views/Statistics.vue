<template>
  <div class="statistics-page">
    <!-- 筛选栏 -->
    <div class="search-card">
      <el-radio-group v-model="queryType" @change="onTypeChange" size="default">
        <el-radio-button value="day">按日</el-radio-button>
        <el-radio-button value="week">按周</el-radio-button>
        <el-radio-button value="month">按月</el-radio-button>
      </el-radio-group>
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
        :shortcuts="dateShortcuts"
        style="margin-left: 16px;"
        @change="loadData"
      />
      <el-button type="default" @click="clearDateRange" style="margin-left: 8px;">
        清除日期
      </el-button>
      <el-select
        v-model="searchForm.customerId"
        filterable
        clearable
        placeholder="全部客户"
        style="margin-left: 16px; width: 180px;"
        @focus="loadAllCustomers"
        @change="loadData"
      >
        <el-option
          v-for="customer in customerList"
          :key="customer.id"
          :label="customer.name"
          :value="customer.id"
        />
      </el-select>
      <el-select
        v-model="searchForm.productId"
        filterable
        clearable
        placeholder="全部商品"
        style="margin-left: 8px; width: 200px;"
        @focus="loadAllProducts"
        @change="loadData"
      >
        <el-option
          v-for="product in productList"
          :key="product.id"
          :label="`${product.name} (${product.code})`"
          :value="product.id"
        />
      </el-select>
      <el-button type="primary" @click="resetFilters" style="margin-left: 8px;">
        重置
      </el-button>
    </div>

    <!-- 汇总卡片 -->
    <div class="summary-row">
      <div class="summary-card">
        <div class="summary-label">期间总销售额</div>
        <div class="summary-value primary">¥{{ totalAmount.toFixed(2) }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">期间订单天数</div>
        <div class="summary-value">{{ trendData.length }} 天</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">TOP 商品</div>
        <div class="summary-value accent">{{ topProduct }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">TOP 客户</div>
        <div class="summary-value accent">{{ topCustomer }}</div>
      </div>
    </div>

    <!-- 趋势图 -->
    <div class="chart-card">
      <div class="card-title">销售额趋势</div>
      <div ref="trendChartEl" class="chart-box" v-loading="loading"></div>
    </div>

    <!-- 排行榜 -->
    <div class="rank-row">
      <div class="chart-card half">
        <div class="card-title">商品销量排行 TOP10</div>
        <div ref="productChartEl" class="chart-box" v-loading="loading"></div>
      </div>
      <div class="chart-card half">
        <div class="card-title">客户消费排行 TOP10</div>
        <div ref="customerChartEl" class="chart-box" v-loading="loading"></div>
      </div>
    </div>

    <!-- 利润分析（仅管理员可见） -->
    <template v-if="authStore.isAdmin">
      <!-- 利润汇总卡片 -->
      <div class="summary-row">
        <div class="summary-card">
          <div class="summary-label">期间总利润</div>
          <div class="summary-value profit">¥{{ profitData.summary.totalProfit.toFixed(2) }}</div>
        </div>
        <div class="summary-card">
          <div class="summary-label">平均利润率</div>
          <div class="summary-value">{{ (profitData.summary.avgProfitRate * 100).toFixed(1) }}%</div>
        </div>
        <div class="summary-card">
          <div class="summary-label">可计算利润商品</div>
          <div class="summary-value accent">{{ profitData.summary.calculableCount }} 种</div>
        </div>
        <div class="summary-card">
          <div class="summary-label">最高利润商品</div>
          <div class="summary-value accent">{{ profitData.summary.topProfitProduct }}</div>
        </div>
      </div>

      <!-- 利润趋势图 -->
      <div class="chart-card" v-if="profitData.trend && profitData.trend.length > 0">
        <div class="card-title">💰 利润趋势</div>
        <div ref="profitChartEl" class="chart-box"></div>
      </div>
      <div class="chart-card" v-else>
        <div class="card-title">💰 利润分析</div>
        <div class="no-data-tip">暂无可统计的利润数据（需要商品设置成本价）</div>
      </div>
    </template>

    <!-- 库存统计 -->
    <div class="section-divider">📦 商品库存统计</div>

    <!-- 库存汇总卡片 -->
    <div class="summary-row">
      <div class="summary-card">
        <div class="summary-label">商品总数</div>
        <div class="summary-value primary">{{ stockData.summary.totalProductCount }} 种</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">库存总量</div>
        <div class="summary-value">{{ stockData.summary.totalStock }} 件</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">库存不足预警</div>
        <div class="summary-value warning">{{ stockData.summary.lowStockCount }} 种</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">零库存商品</div>
        <div class="summary-value danger">{{ stockData.summary.zeroStockCount }} 种</div>
      </div>
    </div>

    <!-- 库存图表 -->
    <div class="rank-row">
      <!-- 商品类别库存分布 -->
      <div class="chart-card half">
        <div class="card-title">商品类别库存分布</div>
        <div ref="categoryStockChartEl" class="chart-box" v-loading="stockLoading"></div>
      </div>
      <!-- 库存排行 TOP10 -->
      <div class="chart-card half">
        <div class="card-title">库存排行 TOP10</div>
        <div ref="stockRankChartEl" class="chart-box" v-loading="stockLoading"></div>
      </div>
    </div>

    <!-- 库存不足商品列表 -->
    <div class="chart-card" v-if="stockData.lowStockProducts.length > 0">
      <div class="card-title">⚠️ 库存不足商品预警（库存 ≤ 10）</div>
      <el-table :data="stockData.lowStockProducts" class="stock-warning-table" stripe>
        <el-table-column prop="name" label="商品名称" width="200" show-overflow-tooltip />
        <el-table-column prop="categoryName" label="类别" width="120" align="center" />
        <el-table-column prop="stock" label="当前库存" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.stock === 0 ? 'danger' : 'warning'" size="small">
              {{ row.stock }} {{ row.unit }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" width="80" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.stock === 0" type="danger" size="small">缺货</el-tag>
            <el-tag v-else type="warning" size="small">库存不足</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <div class="chart-card" v-else>
      <div class="card-title">⚠️ 库存不足商品预警</div>
      <div class="no-data-tip">✅ 所有商品库存充足</div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick, reactive } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { statisticsApi, customerApi, productApi } from '@/api/index.js'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()

// ---------- 状态 ----------
const loading = ref(false)
const queryType = ref('day')

// 默认最近 30 天
const today = new Date()
const thirtyDaysAgo = new Date(today)
thirtyDaysAgo.setDate(today.getDate() - 29)
const fmt = (d) => d.toISOString().slice(0, 10)
const dateRange = ref([fmt(thirtyDaysAgo), fmt(today)])

// 筛选条件
const searchForm = reactive({
  customerId: null,
  productId: null
})

// 客户和商品列表
const customerList = ref([])
const productList = ref([])
const customerLoading = ref(false)
const productLoading = ref(false)

const trendData = ref([])
const productRank = ref([])
const customerRank = ref([])
const profitData = ref({
  trend: [],
  summary: {
    totalProfit: 0,
    avgProfitRate: 0,
    calculableCount: 0,
    topProfitProduct: '-'
  },
  productRank: [],
  customerRank: []
})

// 库存统计数据
const stockLoading = ref(false)
const stockData = ref({
  summary: {
    totalProductCount: 0,
    totalStock: 0,
    lowStockCount: 0,
    zeroStockCount: 0
  },
  categoryStock: [],
  lowStockProducts: [],
  stockRank: []
})

// ---------- 汇总计算 ----------
const totalAmount = computed(() =>
  trendData.value.reduce((s, i) => s + Number(i.amount || 0), 0)
)
const topProduct = computed(() => productRank.value[0]?.productName || '-')
const topCustomer = computed(() => customerRank.value[0]?.customerName || '-')

// ---------- 图表实例 ----------
const trendChartEl = ref(null)
const productChartEl = ref(null)
const customerChartEl = ref(null)
const profitChartEl = ref(null)
const categoryStockChartEl = ref(null)
const stockRankChartEl = ref(null)
let trendChart = null
let productChart = null
let customerChart = null
let profitChart = null
let categoryStockChart = null
let stockRankChart = null

// 检测是否为移动设备
const isMobileDevice = () => window.innerWidth <= 768

// 获取响应式图表配置
const getResponsiveChartConfig = () => {
  const isMobile = isMobileDevice()
  return {
    fontSize: isMobile ? 10 : 12,
    gridLeft: isMobile ? 80 : 120,
    gridRight: isMobile ? 10 : 20,
    gridTop: isMobile ? 5 : 10,
    gridBottom: isMobile ? 25 : 30,
    symbolSize: isMobile ? 4 : 6,
    lineWidth: isMobile ? 1.5 : 2,
    labelFontSize: isMobile ? 10 : 12
  }
}

// ---------- 日期快捷选项 ----------
const dateShortcuts = [
  { text: '最近7天',  value: () => { const e = new Date(); const s = new Date(); s.setDate(e.getDate()-6); return [fmt(s), fmt(e)] } },
  { text: '最近30天', value: () => { const e = new Date(); const s = new Date(); s.setDate(e.getDate()-29); return [fmt(s), fmt(e)] } },
  { text: '本月',     value: () => { const e = new Date(); const s = new Date(e.getFullYear(), e.getMonth(), 1); return [fmt(s), fmt(e)] } },
  { text: '本年',     value: () => { const e = new Date(); const s = new Date(e.getFullYear(), 0, 1); return [fmt(s), fmt(e)] } },
]

// ---------- 加载数据 ----------
async function loadData() {
  loading.value = true
  try {
    const params = {
      type: queryType.value
    }

    // 如果有日期范围，添加 start 和 end
    if (dateRange.value) {
      params.start = dateRange.value[0]
      params.end = dateRange.value[1]
    }

    // 如果有客户筛选，添加 customerId
    if (searchForm.customerId) {
      params.customerId = searchForm.customerId
    }

    // 如果有商品筛选，添加 productId
    if (searchForm.productId) {
      params.productId = searchForm.productId
    }

    const res = await statisticsApi.get(params)
    trendData.value = res.data.trend || []
    productRank.value = res.data.productRank || []
    customerRank.value = res.data.customerRank || []
    await nextTick()
    renderCharts()
    // 管理员同时加载利润数据
    if (authStore.isAdmin) {
      await loadProfitStatistics()
    }
  } finally {
    loading.value = false
  }
}

function onTypeChange() {
  loadData()
}

// ---------- 加载利润统计（仅管理员） ----------
async function loadProfitStatistics() {
  if (!authStore.isAdmin) return
  try {
    const params = {
      type: queryType.value
    }

    // 如果有日期范围，添加 start 和 end
    if (dateRange.value) {
      params.start = dateRange.value[0]
      params.end = dateRange.value[1]
    }

    // 如果有客户筛选，添加 customerId
    if (searchForm.customerId) {
      params.customerId = searchForm.customerId
    }

    // 如果有商品筛选，添加 productId
    if (searchForm.productId) {
      params.productId = searchForm.productId
    }

    const res = await statisticsApi.getProfit(params)
    const data = res.data || {}
    profitData.value = {
      trend: data.profitTrend || [],
      summary: {
        totalProfit: Number(data.totalProfit || 0),
        avgProfitRate: Number(data.avgProfitRate || 0),
        calculableCount: Number(data.profitableProductCount || 0),
        topProfitProduct: data.topProfitProduct || '-'
      },
      productRank: data.productRank || [],
      customerRank: data.customerRank || []
    }
    await nextTick()
    renderProfitChart()
  } catch (error) {
    if (error.message === '无权限访问') {
      const wasAdmin = authStore.isAdmin
      authStore.logout()
      if (wasAdmin) {
        ElMessage.info('管理员登录已过期，请重新登录')
      }
      return
    }

    console.error('加载利润数据失败:', error)
    ElMessage.error(error.message || '加载利润数据失败')
  }
}

// ---------- 加载客户列表 ----------
async function loadAllCustomers() {
  if (customerList.value.length > 0) return

  try {
    customerLoading.value = true
    const res = await customerApi.getPage({
      current: 1,
      size: 1000
    })
    customerList.value = res.data.records
  } catch (err) {
    console.error('加载客户列表失败', err)
  } finally {
    customerLoading.value = false
  }
}

// ---------- 加载商品列表 ----------
async function loadAllProducts() {
  if (productList.value.length > 0) return

  try {
    productLoading.value = true
    const res = await productApi.getPage({
      current: 1,
      size: 1000
    })
    productList.value = res.data.records
  } catch (err) {
    console.error('加载商品列表失败', err)
  } finally {
    productLoading.value = false
  }
}

// ---------- 清除日期范围 ----------
function clearDateRange() {
  dateRange.value = null
  loadData()
}

// ---------- 重置所有筛选条件 ----------
function resetFilters() {
  // 重置为最近30天
  const end = new Date()
  const start = new Date()
  start.setDate(end.getDate() - 29)
  dateRange.value = [fmt(start), fmt(end)]

  // 清空客户和商品筛选
  searchForm.customerId = null
  searchForm.productId = null

  // 重新加载数据
  loadData()
}

// ---------- 加载库存统计 ----------
async function loadStockStatistics() {
  stockLoading.value = true
  try {
    const res = await statisticsApi.getStock()
    const data = res.data || {}
    stockData.value = {
      summary: {
        totalProductCount: data.totalProductCount || 0,
        totalStock: data.totalStock || 0,
        lowStockCount: data.lowStockCount || 0,
        zeroStockCount: data.zeroStockCount || 0
      },
      categoryStock: data.categoryStock || [],
      lowStockProducts: data.lowStockProducts || [],
      stockRank: data.stockRank || []
    }
    await nextTick()
    renderStockCharts()
  } catch (error) {
    console.error('加载库存数据失败:', error)
  } finally {
    stockLoading.value = false
  }
}

// ---------- 渲染图表 ----------
function renderCharts() {
  renderTrend()
  renderProductRank()
  renderCustomerRank()
}

function renderTrend() {
  if (!trendChartEl.value) return
  if (!trendChart) trendChart = echarts.init(trendChartEl.value)
  const config = getResponsiveChartConfig()
  trendChart.setOption({
    tooltip: { trigger: 'axis', valueFormatter: v => '¥' + Number(v).toFixed(2) },
    grid: { left: 60, right: config.gridRight, top: config.gridTop + 15, bottom: config.gridBottom + 10 },
    xAxis: {
      type: 'category',
      data: trendData.value.map(i => i.date),
      axisLabel: { rotate: trendData.value.length > 20 ? 30 : 0, fontSize: config.fontSize }
    },
    yAxis: { type: 'value', axisLabel: { formatter: v => '¥' + v, fontSize: config.fontSize } },
    series: [{
      type: 'line',
      data: trendData.value.map(i => Number(i.amount).toFixed(2)),
      smooth: true,
      symbol: 'circle',
      symbolSize: config.symbolSize,
      lineStyle: { color: '#4f46e5', width: config.lineWidth },
      itemStyle: { color: '#4f46e5' },
      areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(79,70,229,0.25)' }, { offset: 1, color: 'rgba(79,70,229,0)' }] } }
    }]
  })
}

function renderProductRank() {
  if (!productChartEl.value) return
  if (!productChart) productChart = echarts.init(productChartEl.value)
  const items = [...productRank.value].reverse()
  const config = getResponsiveChartConfig()
  productChart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: config.gridLeft, right: config.gridRight, top: config.gridTop, bottom: config.gridBottom },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: items.map(i => i.productName), axisLabel: { fontSize: config.fontSize } },
    series: [{
      type: 'bar',
      data: items.map(i => i.totalQuantity),
      itemStyle: { color: '#10b981', borderRadius: [0, 4, 4, 0] },
      label: { show: true, position: 'right', formatter: '{c} 件', fontSize: config.labelFontSize }
    }]
  })
}

function renderCustomerRank() {
  if (!customerChartEl.value) return
  if (!customerChart) customerChart = echarts.init(customerChartEl.value)
  const items = [...customerRank.value].reverse()
  const config = getResponsiveChartConfig()
  customerChart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => '¥' + Number(v).toFixed(2) },
    grid: { left: config.gridLeft - 20, right: config.gridRight, top: config.gridTop, bottom: config.gridBottom },
    xAxis: { type: 'value', axisLabel: { formatter: v => '¥' + v, fontSize: config.fontSize } },
    yAxis: { type: 'category', data: items.map(i => i.customerName), axisLabel: { fontSize: config.fontSize } },
    series: [{
      type: 'bar',
      data: items.map(i => Number(i.totalAmount).toFixed(2)),
      itemStyle: { color: '#f59e0b', borderRadius: [0, 4, 4, 0] },
      label: { show: true, position: 'right', formatter: p => '¥' + Number(p.value).toFixed(0), fontSize: config.labelFontSize }
    }]
  })
}

function renderProfitChart() {
  if (!profitChartEl.value) return
  if (!profitChart) profitChart = echarts.init(profitChartEl.value)
  const config = getResponsiveChartConfig()
  profitChart.setOption({
    tooltip: { trigger: 'axis', valueFormatter: v => '¥' + Number(v).toFixed(2) },
    grid: { left: 60, right: config.gridRight, top: config.gridTop + 15, bottom: config.gridBottom + 10 },
    xAxis: {
      type: 'category',
      data: profitData.value.trend.map(i => i.date),
      axisLabel: { rotate: profitData.value.trend.length > 20 ? 30 : 0, fontSize: config.fontSize }
    },
    yAxis: { type: 'value', axisLabel: { formatter: v => '¥' + v, fontSize: config.fontSize } },
    series: [{
      type: 'line',
      data: profitData.value.trend.map(i => Number(i.profit).toFixed(2)),
      smooth: true,
      symbol: 'circle',
      symbolSize: config.symbolSize,
      lineStyle: { color: '#10b981', width: config.lineWidth },
      itemStyle: { color: '#10b981' },
      areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(16,185,129,0.25)' }, { offset: 1, color: 'rgba(16,185,129,0)' }] } }
    }]
  })
}

// ---------- 渲染库存图表 ----------
function renderStockCharts() {
  renderCategoryStockChart()
  renderStockRankChart()
}

function renderCategoryStockChart() {
  if (!categoryStockChartEl.value) return
  if (!categoryStockChart) categoryStockChart = echarts.init(categoryStockChartEl.value)
  const data = stockData.value.categoryStock.map(item => ({
    name: item.categoryName,
    value: item.stock
  }))
  categoryStockChart.setOption({
    tooltip: {
      trigger: 'item',
      formatter: '{b}: {c} 件 ({d}%)'
    },
    legend: {
      orient: 'vertical',
      right: 10,
      top: 'middle',
      formatter: name => {
        const item = stockData.value.categoryStock.find(i => i.categoryName === name)
        return `${name} (${item?.productCount || 0}种)`
      }
    },
    series: [{
      type: 'pie',
      radius: ['40%', '70%'],
      center: ['40%', '50%'],
      data: data,
      emphasis: {
        itemStyle: {
          shadowBlur: 10,
          shadowOffsetX: 0,
          shadowColor: 'rgba(0, 0, 0, 0.5)'
        }
      },
      label: {
        formatter: '{b}\n{c} 件'
      }
    }]
  })
}

function renderStockRankChart() {
  if (!stockRankChartEl.value) return
  if (!stockRankChart) stockRankChart = echarts.init(stockRankChartEl.value)
  const items = [...stockData.value.stockRank].reverse()
  stockRankChart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: params => {
        const item = params[0]
        return `${item.name}<br/>库存: ${item.value} 件`
      }
    },
    grid: { left: 140, right: 20, top: 10, bottom: 30 },
    xAxis: { type: 'value' },
    yAxis: {
      type: 'category',
      data: items.map(i => i.productName),
      axisLabel: { fontSize: 12 }
    },
    series: [{
      type: 'bar',
      data: items.map(i => i.stock),
      itemStyle: {
        color: '#6366f1',
        borderRadius: [0, 4, 4, 0]
      },
      label: {
        show: true,
        position: 'right',
        formatter: '{c} 件'
      }
    }]
  })
}

// ---------- 响应式 resize ----------
function handleResize() {
  trendChart?.resize()
  productChart?.resize()
  customerChart?.resize()
  profitChart?.resize()
  categoryStockChart?.resize()
  stockRankChart?.resize()
}

onMounted(() => {
  loadData()
  loadStockStatistics()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  trendChart?.dispose()
  productChart?.dispose()
  customerChart?.dispose()
  profitChart?.dispose()
  categoryStockChart?.dispose()
  stockRankChart?.dispose()
})
</script>

<style scoped>
.statistics-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.search-card {
  background: white;
  border-radius: var(--radius-md);
  padding: 16px 24px;
  display: flex;
  align-items: center;
  box-shadow: var(--shadow-sm);
  flex-wrap: wrap;
  gap: 12px;
}

.summary-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.summary-card {
  background: white;
  border-radius: var(--radius-md);
  padding: 20px 24px;
  box-shadow: var(--shadow-sm);
}

.summary-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.summary-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-main);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.summary-value.primary {
  color: var(--primary-color);
}

.summary-value.accent {
  font-size: 18px;
  color: #10b981;
}

.summary-value.profit {
  color: #10b981;
}

.summary-value.warning {
  color: #f59e0b;
}

.summary-value.danger {
  color: #ef4444;
}

.section-divider {
  background: linear-gradient(135deg, #6366f1 0%, #8b5cf6 100%);
  color: white;
  padding: 12px 24px;
  border-radius: var(--radius-md);
  font-size: 16px;
  font-weight: 600;
  margin: 24px 0 16px 0;
  box-shadow: var(--shadow-md);
}

.stock-warning-table {
  margin-top: 12px;
}

.chart-card {
  background: white;
  border-radius: var(--radius-md);
  padding: 20px 24px;
  box-shadow: var(--shadow-sm);
}

.chart-card.half {
  flex: 1;
  min-width: 0;
}

.rank-row {
  display: flex;
  gap: 20px;
}

.card-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-main);
  margin-bottom: 16px;
}

.chart-box {
  width: 100%;
  height: 320px;
}

.no-data-tip {
  text-align: center;
  padding: 100px 0;
  color: var(--text-secondary);
  font-size: 14px;
}

@media (max-width: 768px) {
  .search-card {
    flex-direction: column;
    align-items: stretch;
  }

  .search-card .el-radio-group {
    width: 100%;
    display: flex;
    justify-content: space-around;
  }

  .search-card .el-date-picker,
  .search-card .el-select,
  .search-card .el-button {
    width: 100% !important;
    margin-left: 0 !important;
    margin-top: 12px;
  }

  .summary-row {
    grid-template-columns: repeat(2, 1fr);
  }

  .rank-row {
    flex-direction: column;
  }

  .chart-box {
    height: 300px !important;
  }
}
</style>
