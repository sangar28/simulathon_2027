import { MotionConfig } from 'framer-motion';
import AppRouter from './routes/AppRouter';

function App() {
  return (
    <MotionConfig reducedMotion="user">
      <AppRouter />
    </MotionConfig>
  );
}

export default App;
