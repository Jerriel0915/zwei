import { onBeforeUnmount, onMounted, ref } from 'vue'

export function useMetric({ fetcher, wsUrl, interval = 5000 }) {
  const data = ref(null)
  const loading = ref(false)
  const connected = ref(false)
  let timer = null
  let socket = null

  const refresh = async () => {
    if (!fetcher) {
      return
    }
    loading.value = true
    try {
      const response = await fetcher()
      data.value = response?.data || null
    } finally {
      loading.value = false
    }
  }

  const connect = () => {
    if (!wsUrl) {
      return
    }
    socket = new WebSocket(wsUrl)
    socket.onopen = () => {
      connected.value = true
    }
    socket.onmessage = (event) => {
      try {
        data.value = JSON.parse(event.data)
      } catch (e) {
      }
    }
    socket.onclose = () => {
      connected.value = false
    }
    socket.onerror = () => {
      connected.value = false
    }
  }

  onMounted(() => {
    refresh()
    connect()
    timer = window.setInterval(refresh, interval)
  })

  onBeforeUnmount(() => {
    if (timer) {
      window.clearInterval(timer)
      timer = null
    }
    if (socket) {
      socket.close()
      socket = null
    }
  })

  return {
    data,
    loading,
    connected,
    refresh
  }
}
