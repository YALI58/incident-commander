import { useMemo, useRef } from 'react'
import { Canvas, useFrame } from '@react-three/fiber'
import { OrbitControls, Html, Line } from '@react-three/drei'
import { EffectComposer, Bloom } from '@react-three/postprocessing'
import * as THREE from 'three'
import { SERVICES } from '../api'

const POS: Record<string, [number, number, number]> = {
  gateway: [-2.4, 1.0, 0],
  order: [0.1, 1.9, 0],
  payment: [2.4, 0.9, 0],
  inventory: [-1.3, -1.5, 0],
  db: [1.5, -1.4, 0],
}
const EDGES: [string, string][] = [
  ['gateway', 'order'],
  ['gateway', 'payment'],
  ['gateway', 'inventory'],
  ['order', 'db'],
  ['payment', 'db'],
  ['inventory', 'db'],
]

function Node({ name, affected, selected, isRoot }: { name: string; affected: boolean; selected: boolean; isRoot: boolean }) {
  const meshRef = useRef<THREE.Mesh>(null)
  const ringRef = useRef<THREE.Mesh>(null)
  useFrame(({ clock }) => {
    const t = clock.getElapsedTime()
    if (meshRef.current) {
      let intensity = 0.5 + 0.18 * Math.sin(t * 1.6)
      if (affected) intensity = 1.5 + 0.9 * Math.sin(t * 4.2)
      if (selected) intensity = 2.6 + 1.0 * Math.sin(t * 6)
      const mat = meshRef.current.material as THREE.MeshStandardMaterial
      mat.emissiveIntensity = intensity
    }
    if (ringRef.current) {
      ringRef.current.rotation.z = t * 0.8
      const s = selected ? 1 + 0.12 * Math.sin(t * 5) : 1
      ringRef.current.scale.set(s, s, s)
    }
  })
  const color = affected ? '#FF3333' : isRoot ? '#60A5FA' : '#3B82F6'
  return (
    <group position={POS[name]}>
      <mesh ref={meshRef}>
        <icosahedronGeometry args={[0.36, 1]} />
        <meshStandardMaterial color={color} emissive={color} emissiveIntensity={0.6} roughness={0.3} metalness={0.2} />
      </mesh>
      {selected && (
        <mesh ref={ringRef}>
          <torusGeometry args={[0.68, 0.022, 8, 48]} />
          <meshBasicMaterial color="#93C5FD" />
        </mesh>
      )}
      <Html position={[0, 0.66, 0]} center distanceFactor={9} className="pointer-events-none select-none">
        <div
          className={`font-mono text-[11px] whitespace-nowrap ${
            affected ? 'text-alarm' : selected ? 'text-blue-300' : 'text-slate-300'
          } ${selected ? 'underline underline-offset-4' : ''}`}
        >
          {name}
          {selected ? ' ◉' : ''}
        </div>
      </Html>
    </group>
  )
}

function Pulse({ from, to, hot, offset }: { from: [number, number, number]; to: [number, number, number]; hot: boolean; offset: number }) {
  const ref = useRef<THREE.Mesh>(null)
  const a = useMemo(() => new THREE.Vector3(...from), [from])
  const b = useMemo(() => new THREE.Vector3(...to), [to])
  useFrame(({ clock }) => {
    if (!ref.current) return
    const t = (clock.getElapsedTime() * 0.3 + offset) % 1
    ref.current.position.lerpVectors(a, b, t)
  })
  return (
    <mesh ref={ref}>
      <sphereGeometry args={[0.045, 8, 8]} />
      <meshBasicMaterial color={hot ? '#FF5555' : '#3B82F6'} />
    </mesh>
  )
}

interface Props {
  affected: string[]
  selected: string | null
  rootCause: string | null
}

export default function TopologyScene({ affected, selected, rootCause }: Props) {
  return (
    <Canvas camera={{ position: [0, 0.4, 9], fov: 42 }} dpr={[1, 2]} aria-label="服务拓扑 3D 舞台" data-testid="topology-canvas" gl={{ preserveDrawingBuffer: true }}>
      <color attach="background" args={['#0B0B10']} />
      <ambientLight intensity={0.6} />
      <pointLight position={[0, 3, 6]} intensity={30} color="#3B82F6" />
      {SERVICES.map((s) => (
        <Node key={s} name={s} affected={affected.includes(s)} selected={selected === s} isRoot={rootCause === s} />
      ))}
      {EDGES.map(([a, b], i) => (
        <group key={a + b}>
          <Line
            points={[POS[a], POS[b]]}
            color={selected === a || selected === b ? '#60A5FA' : '#262632'}
            lineWidth={1.4}
          />
          <Pulse from={POS[a]} to={POS[b]} hot={affected.includes(a) && affected.includes(b)} offset={i * 0.17} />
        </group>
      ))}
      <OrbitControls enablePan={false} autoRotate autoRotateSpeed={0.35} minDistance={5} maxDistance={14} />
      <EffectComposer>
        <Bloom intensity={1.1} luminanceThreshold={0.18} mipmapBlur />
      </EffectComposer>
    </Canvas>
  )
}
