const schemaRegistry = {
  'layout-setting': 'object',
  'device-history-query-cache': 'object'
}

function detectType(value) {
  if (Array.isArray(value)) {
    return 'array'
  }
  if (value === null) {
    return 'null'
  }
  return typeof value
}

function validateSchema(key, value) {
  const expectedType = schemaRegistry[key]
  if (!expectedType) {
    return true
  }
  const actualType = detectType(value)
  return expectedType === actualType
}

function logCacheOperation(scope, operation, key, value) {
  const type = detectType(value)
  if (import.meta.env.DEV) {
    console.debug(`[cache:${scope}] ${operation} key=${key} type=${type}`)
  }
}

const sessionCache = {
  set (key, value) {
    if (!sessionStorage) {
      return
    }
    if (key != null && value != null) {
      logCacheOperation('session', 'write', key, value)
      sessionStorage.setItem(key, value)
    }
  },
  get (key) {
    if (!sessionStorage) {
      return null
    }
    if (key == null) {
      return null
    }
    const value = sessionStorage.getItem(key)
    logCacheOperation('session', 'read', key, value)
    return value
  },
  setJSON (key, jsonValue) {
    if (jsonValue != null) {
      this.set(key, JSON.stringify(jsonValue))
    }
  },
  getJSON (key) {
    const value = this.get(key)
    if (value != null) {
      try {
        const data = JSON.parse(value)
        if (!validateSchema(key, data)) {
          this.remove(key)
          return null
        }
        return data
      } catch (e) {
        this.remove(key)
      }
    }
    return null
  },
  remove (key) {
    sessionStorage.removeItem(key)
  }
}
const localCache = {
  set (key, value) {
    if (!localStorage) {
      return
    }
    if (key != null && value != null) {
      logCacheOperation('local', 'write', key, value)
      localStorage.setItem(key, value)
    }
  },
  get (key) {
    if (!localStorage) {
      return null
    }
    if (key == null) {
      return null
    }
    const value = localStorage.getItem(key)
    logCacheOperation('local', 'read', key, value)
    return value
  },
  setJSON (key, jsonValue) {
    if (jsonValue != null) {
      if (!validateSchema(key, jsonValue)) {
        throw new Error(`local cache schema mismatch key=${key}`)
      }
      this.set(key, JSON.stringify(jsonValue))
    }
  },
  getJSON (key) {
    const value = this.get(key)
    if (value != null) {
      try {
        const data = JSON.parse(value)
        if (!validateSchema(key, data)) {
          this.remove(key)
          return null
        }
        return data
      } catch (e) {
        this.remove(key)
      }
    }
    return null
  },
  remove (key) {
    localStorage.removeItem(key)
  }
}

export default {
  /**
   * 会话级缓存
   */
  session: sessionCache,
  /**
   * 本地缓存
   */
  local: localCache
}
