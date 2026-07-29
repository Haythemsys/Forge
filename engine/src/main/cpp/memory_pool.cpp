#include <vector>
#include <memory>
#include <android/log.h>
#include <cstring>

#define LOG_TAG "MotionForge.Memory"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace motionforge {

constexpr size_t MAX_FRAME_POOL_SIZE = 8;

struct FrameSlot {
    uint8_t* data;
    size_t size;
    bool inUse;
    int64_t timestampNs;

    FrameSlot() : data(nullptr), size(0), inUse(false), timestampNs(0) {}
};

class FramePool {
public:
    FramePool() : m_frameWidth(0), m_frameHeight(0) {}

    ~FramePool() { releaseAll(); }

    bool init(size_t width, size_t height) {
        releaseAll();
        m_frameWidth = width;
        m_frameHeight = height;
        size_t frameSize = width * height * 4; // RGBA

        for (auto& slot : m_slots) {
            slot.data = new uint8_t[frameSize];
            if (!slot.data) {
                LOGI("Failed to allocate frame buffer");
                return false;
            }
            slot.size = frameSize;
            slot.inUse = false;
        }
        LOGI("FramePool initialized: %zu slots of %zux%zu (RGBA)", m_slots.size(), width, height);
        return true;
    }

    uint8_t* acquire(int64_t timestampNs) {
        for (auto& slot : m_slots) {
            if (!slot.inUse) {
                slot.inUse = true;
                slot.timestampNs = timestampNs;
                std::memset(slot.data, 0, slot.size);
                return slot.data;
            }
        }
        // All slots in use — return nullptr (caller should handle gracefully)
        LOGI("FramePool exhausted, no free slot available");
        return nullptr;
    }

    void release(uint8_t* data) {
        for (auto& slot : m_slots) {
            if (slot.data == data) {
                slot.inUse = false;
                return;
            }
        }
    }

    void releaseAll() {
        for (auto& slot : m_slots) {
            delete[] slot.data;
            slot.data = nullptr;
            slot.inUse = false;
        }
        m_frameWidth = 0;
        m_frameHeight = 0;
    }

private:
    std::vector<FrameSlot> m_slots = std::vector<FrameSlot>(MAX_FRAME_POOL_SIZE);
    size_t m_frameWidth;
    size_t m_frameHeight;
};

static FramePool s_framePool;

} // namespace motionforge
